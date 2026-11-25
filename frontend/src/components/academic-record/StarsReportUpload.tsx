import { useId, useState } from 'react'
import type { FormEvent } from 'react'
import Icon from '../common/Icon'
import ErrorMessage from '../common/ErrorMessage'
import LoadingIndicator from '../common/LoadingIndicator'

export default function StarsReportUpload({ onUpload, busy }: { onUpload: (file: File) => void; busy: boolean }) {
  const id = useId()
  const [file, setFile] = useState<File | null>(null)
  const [error, setError] = useState('')
  const [dragging, setDragging] = useState(false)

  function choose(next: File | null) {
    setError('')
    if (next && !/\.pdf$/i.test(next.name)) {
      setError('Choose a PDF file.')
      setFile(null)
      return
    }
    if (next && (next.size === 0 || next.size > 10 * 1024 * 1024)) {
      setError('Choose a PDF between 1 byte and 10 MB.')
      setFile(null)
      return
    }
    setFile(next)
  }

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (file && !busy) onUpload(file)
  }

  return (
    <form className="form-stack" onSubmit={submit}>
      <div className={`drop-zone ${dragging ? 'dragging' : ''}`}
        onDragOver={event => { event.preventDefault(); if (!busy) setDragging(true) }}
        onDragLeave={() => setDragging(false)}
        onDrop={event => {
          event.preventDefault()
          setDragging(false)
          if (!busy) choose(event.dataTransfer.files[0] ?? null)
        }}>
        <span className="tile-icon"><Icon name="upload" size={23} /></span>
        <strong>{file?.name ?? 'Drag your STARS report here'}</strong>
        <span className="muted">PDF up to 10 MB</span>
        <input id={id} className="visually-hidden upload-input" type="file" accept=".pdf,application/pdf" disabled={busy}
          onChange={event => { choose(event.target.files?.[0] ?? null); event.target.value = '' }} />
        <label htmlFor={id} className="button secondary small">Choose PDF</label>
      </div>
      {error && <ErrorMessage message={error} />}
      <div className="actions">
        <button className="button primary" disabled={!file || busy}>Upload and parse</button>
        {busy && <LoadingIndicator label="Parsing your STARS report…" />}
      </div>
    </form>
  )
}
