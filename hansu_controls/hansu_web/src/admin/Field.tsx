import { cloneElement, useId, type ReactElement } from 'react'

/** A labelled form field: wires the label, the hint or error text, and the required marker to its one input. */
export default function Field({ label, error, hint, required, wide, children }: {
  label: string
  error?: string
  hint?: string
  required?: boolean
  wide?: boolean
  children: ReactElement<{ id?: string; 'aria-describedby'?: string }>
}) {
  const id = useId()
  const noteId = `${id}-note`
  const note = error ?? hint
  return (
    <div className={wide ? 'field wide' : 'field'}>
      <label className="field-label" htmlFor={id}>
        {label}
        {required && <span className="req"><span aria-hidden="true"> *</span><span className="sr-only"> (required)</span></span>}
      </label>
      {cloneElement(children, { id, 'aria-describedby': note ? noteId : undefined })}
      {note && <span id={noteId} className={error ? 'field-error' : 'field-hint'}>{note}</span>}
    </div>
  )
}
