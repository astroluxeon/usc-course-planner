#!/usr/bin/env node
/**
 * Builds a catalog JSON file from USC's Schedule of Classes API.
 *
 *   node backend/tools/build-catalog.mjs 20271
 *   node backend/tools/build-catalog.mjs 20271 --no-sections -o /tmp/catalog.json
 *
 * Term codes are five digits: four for the year, then 1 Spring, 2 Summer, 3 Fall.
 * So 20271 is Spring 2027. Only the terms USC currently publishes will work;
 * archived terms return nothing.
 *
 * Why a script and not a hand-edited file: the catalog is the only thing that can
 * complete the course titles STARS cuts off at 29 characters, and doing that for
 * real students means every course USC offers, not a handful. docs/catalog-updates.md
 * already asks for one file per term, so this regenerates that file per term.
 *
 * A caveat worth knowing before trusting the output. Some of USC's course records
 * are stored cut at 60 characters, for example EE 364 as "Probability and Statistics
 * for Engineers and Computer Scient". Longer titles exist in the same data, so it is
 * not a universal limit, but nothing downstream can recover a title cut at source.
 * Titles of exactly 60 characters are counted and reported at the end; some of those
 * are complete and some are not.
 */

const API = 'https://classes.usc.edu/api';
const TITLE_CAP = 60;

// CourseDataService rejects a course outside this range and aborts the whole
// import, so courses USC lists outside it are left out rather than taking the
// file down with them. Real examples: zero-unit practicums, half-unit
// internships, and a few 10-to-14-unit courses.
const MAX_INSTRUCTOR = 120;
const MIN_UNITS = 1;
const MAX_UNITS = 8;
const CONCURRENCY = 4;

const args = process.argv.slice(2);
const termCode = (args.find((a) => /^\d{5}$/.test(a)) ?? '20271').trim();
const withSections = !args.includes('--no-sections');
const outIndex = args.indexOf('-o');

const TERMS = { 1: 'SPRING', 2: 'SUMMER', 3: 'FALL' };
const term = TERMS[termCode[4]];
const year = Number(termCode.slice(0, 4));
if (!term) {
  console.error(`Term code ${termCode} must end in 1 (Spring), 2 (Summer) or 3 (Fall).`);
  process.exit(1);
}

// One file per term, named for it. catalog.json is deliberately NOT the default:
// it is the small fixture CourseDataServiceTest and PlanCatalogResolverTest assert
// against, and overwriting it breaks them.
const outPath = outIndex >= 0 ? args[outIndex + 1]
  : `backend/src/main/resources/catalog/catalog-${term.toLowerCase()}-${year}.json`;

/** USC's rnrMode maps onto the SectionType enum; anything else is skipped. */
const SECTION_TYPES = {
  lecture: 'LECTURE', lec: 'LECTURE',
  lab: 'LAB',
  discussion: 'DISCUSSION', dis: 'DISCUSSION',
  quiz: 'QUIZ', qz: 'QUIZ',
};

const HH_MM = /^([01]\d|2[0-3]):[0-5]\d$/;

const DAYS = { mon: 'MON', tue: 'TUE', wed: 'WED', thu: 'THU', fri: 'FRI', sat: 'SAT', sun: 'SUN' };

// node:https rather than fetch, because fetch is only global from Node 18 and a
// conda or system node can easily be older. This works anywhere ES modules do.
import { get as httpsGet } from 'node:https';

function fetchJson(url) {
  return new Promise((resolve, reject) => {
    const req = httpsGet(url, { headers: { accept: 'application/json' } }, (res) => {
      if (res.statusCode === 301 || res.statusCode === 302) {
        res.resume();
        resolve(fetchJson(new URL(res.headers.location, url).toString()));
        return;
      }
      if (res.statusCode !== 200) {
        res.resume();
        reject(new Error(`HTTP ${res.statusCode}`));
        return;
      }
      res.setEncoding('utf8');
      let body = '';
      res.on('data', (chunk) => { body += chunk; });
      res.on('end', () => {
        try { resolve(JSON.parse(body)); }
        catch (e) { reject(new Error(`bad JSON: ${e.message}`)); }
      });
    });
    req.on('error', reject);
    req.setTimeout(30000, () => req.destroy(new Error('timed out')));
  });
}

/** Turns the two failures people actually hit into instructions rather than noise. */
function explain(message) {
  if (/self.signed certificate|unable to verify|UNABLE_TO_GET_ISSUER/i.test(message)) {
    return `${message}\n\n  Node does not trust the certificate it was served. This is usually an old\n`
      + '  Node with a stale CA list, or a network that inspects TLS (a VPN or campus\n'
      + '  proxy). Try a current Node first:\n\n'
      + '      source ~/.nvm/nvm.sh && nvm use 22\n\n'
      + '  If it still fails, you are behind TLS inspection. Export that root\n'
      + '  certificate from Keychain Access and point Node at it:\n\n'
      + '      NODE_EXTRA_CA_CERTS=/path/to/root.pem node backend/tools/build-catalog.mjs 20271\n\n'
      + '  Do not disable certificate checking to get past this.';
  }
  if (/EAI_AGAIN|ENOTFOUND/i.test(message)) {
    return `${message}\n\n  DNS could not resolve classes.usc.edu. Check the network connection.`;
  }
  return message;
}

async function getJson(url, attempt = 1) {
  try {
    return await fetchJson(url);
  } catch (cause) {
    if (attempt >= 3) {
      throw new Error(`${url} failed after 3 tries: ${explain(cause.message)}`);
    }
    await new Promise((r) => setTimeout(r, 400 * attempt));
    return getJson(url, attempt + 1);
  }
}

/** Collapses the space padding USC leaves in some title fields. */
const tidy = (s) => (typeof s === 'string' ? s.replace(/\s+/g, ' ').trim() : '');

export function toCourse(raw, withSections = true) {
  const prefix = raw.scheduledCourseCode?.prefix ?? raw.publishedCourseCode?.prefix;
  const number = raw.classNumber;
  if (!prefix || !number) return null;

  // STARS and the catalog both keep the suffix on the code, so CSCI 103 with an
  // "L" suffix is CSCI 103L. That is what makes a STARS row match a catalog row.
  const code = `${prefix} ${number}${tidy(raw.suffix)}`;
  const title = tidy(raw.name);
  if (!title) return null;

  const units = Array.isArray(raw.courseUnits) && raw.courseUnits.length
    ? Number(raw.courseUnits[0])
    : Number(raw.maxUnits ?? 0);

  const prerequisites = [...new Set(
    (raw.prerequisiteCourseCodes ?? [])
      .flatMap((p) => JSON.stringify(p).match(/[A-Z]{2,5} \d{3}[A-Z]?/g) ?? []),
  )];

  const course = {
    code,
    title,
    units: Number.isFinite(units) ? units : 0,
    department: prefix,
    tags: raw.geCode ? [`GE-${tidy(raw.geCode)}`] : [],
    prerequisites,
  };

  const description = tidy(raw.description);
  if (description) course.description = description;

  if (withSections) {
    course.sections = (raw.sections ?? []).flatMap((s) => {
      const id = Number.parseInt(s.sisSectionId, 10);
      const type = SECTION_TYPES[tidy(s.rnrMode).toLowerCase()];
      if (!Number.isInteger(id) || !type) return [];
      const meetings = (s.schedule ?? []).flatMap((m) => {
        const days = (m.days ?? []).map((d) => DAYS[String(d).slice(0, 3).toLowerCase()]).filter(Boolean);
        // USC writes "TBA" for a time it has not set yet. The importer needs HH:mm
        // and a meeting that does not end before it starts, so anything else is
        // left off the section rather than failing the whole file.
        if (!days.length || !HH_MM.test(m.startTime ?? '') || !HH_MM.test(m.endTime ?? '')) return [];
        if (m.endTime < m.startTime) return [];
        return [{ days, start: m.startTime, end: m.endTime }];
      });
      // sections.instructor is VARCHAR(120). A team-taught section can list more
      // names than fit, so keep whole names up to the limit instead of cutting one.
      let instructor = '';
      for (const name of (s.instructors ?? [])
        .map((i) => tidy(`${i.firstName ?? ''} ${i.lastName ?? ''}`)).filter(Boolean)) {
        const next = instructor ? `${instructor}, ${name}` : name;
        if (next.length > MAX_INSTRUCTOR) break;
        instructor = next;
      }
      const section = { id, type, meetings };
      if (instructor) section.instructor = instructor;
      if (Number.isFinite(s.totalSeats)) section.capacity = s.totalSeats;
      return [section];
    });
  }
  return course;
}

async function mapLimit(items, limit, fn) {
  const out = [];
  let i = 0;
  await Promise.all(Array.from({ length: Math.min(limit, items.length) }, async () => {
    while (i < items.length) {
      const mine = i++;
      out[mine] = await fn(items[mine], mine);
    }
  }));
  return out;
}

export async function main() {
  const programs = await getJson(`${API}/Programs/TermCode?termCode=${termCode}`);
  const pairs = programs.flatMap((p) =>
    (p.schools ?? []).map((s) => ({ school: s.prefix, program: p.prefix })));
  console.error(`${term} ${year}: ${pairs.length} school/program pairs to fetch`);

  let done = 0;
  const results = await mapLimit(pairs, CONCURRENCY, async ({ school, program }) => {
    try {
      const data = await getJson(
        `${API}/Courses/CoursesByTermSchoolProgram`
        + `?termCode=${termCode}&school=${encodeURIComponent(school)}&program=${encodeURIComponent(program)}`,
      );
      return data?.courses ?? [];
    } catch (e) {
      console.error(`  skipped ${school}/${program}: ${e.message}`);
      return [];
    } finally {
      if (++done % 25 === 0) console.error(`  ${done}/${pairs.length}`);
    }
  });

  // A cross-listed course shows up under more than one program; keep the first.
  const byCode = new Map();
  let capped = 0;
  const outOfRange = [];
  const seenSections = new Set();
  for (const raw of results.flat()) {
    const course = toCourse(raw, withSections);
    if (!course || byCode.has(course.code)) continue;
    if (!(course.units >= MIN_UNITS && course.units <= MAX_UNITS)) {
      outOfRange.push(`${course.code} (${course.units}u)`);
      continue;
    }
    if (course.title.length === TITLE_CAP) capped++;
    if (course.sections) {
      course.sections = course.sections.filter((section) => {
        if (seenSections.has(section.id)) return false;
        seenSections.add(section.id);
        return true;
      });
    }
    byCode.set(course.code, course);
  }

  // USC lists prerequisites without the suffix ("CSCI 103") while course codes carry
  // it ("CSCI 103L"), so left alone every one of them would import as an unknown-
  // prerequisite warning. Point each at the real course when exactly one matches.
  const byBareCode = new Map();
  for (const code of byCode.keys()) {
    const bare = code.replace(/[A-Za-z]+$/, '').trim();
    if (byBareCode.has(bare)) byBareCode.set(bare, null); // ambiguous, leave it alone
    else byBareCode.set(bare, code);
  }
  let repointed = 0;
  for (const course of byCode.values()) {
    course.prerequisites = [...new Set(course.prerequisites.map((p) => {
      if (byCode.has(p)) return p;
      const match = byBareCode.get(p);
      if (match) { repointed++; return match; }
      return p;
    }))].filter((p) => p !== course.code);
  }

  const courses = [...byCode.values()].sort((a, b) => a.code.localeCompare(b.code));
  const danglingPrereqs = courses
    .flatMap((c) => c.prerequisites)
    .filter((p) => !byCode.has(p)).length;
  const tags = [...new Set(courses.flatMap((c) => c.tags))]
    .sort()
    .map((name) => ({ name, description: `USC general education category ${name.replace('GE-', '')}` }));

  const { writeFile, mkdir } = await import('node:fs/promises');
  const { dirname } = await import('node:path');
  await mkdir(dirname(outPath), { recursive: true });
  await writeFile(outPath, `${JSON.stringify({ term, year, completeTerm: withSections, tags, courses }, null, 2)}\n`);

  console.error(`\nwrote ${outPath}`);
  console.error(`  ${courses.length} courses, ${tags.length} GE tags`);
  console.error(`  ${repointed} prerequisite reference(s) repointed to their suffixed course code`);
  console.error(`  ${danglingPrereqs} prerequisite reference(s) point at courses not offered this term`);
  console.error(`  ${capped} title(s) are exactly ${TITLE_CAP} characters, where some USC records are cut, so they may be incomplete`);
  if (outOfRange.length) {
    console.error(`  ${outOfRange.length} course(s) left out: units outside the ${MIN_UNITS}-${MAX_UNITS}`
      + ' range CourseDataService accepts, e.g. ' + outOfRange.slice(0, 3).join(', '));
  }
}

import { pathToFileURL } from 'node:url';
if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  await main();
}
