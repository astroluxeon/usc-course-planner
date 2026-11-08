import StarsReportUpload from '../components/academic-record/StarsReportUpload'
import DegreeProgress from '../components/academic-record/DegreeProgress'

export default function StarsReportPage() {
  // Provides STARS report upload and degree progress tracking.
  return (
    <>
      <h1>STARS upload and degree tracking</h1>
      <StarsReportUpload />
      <DegreeProgress />
    </>
  )
}
