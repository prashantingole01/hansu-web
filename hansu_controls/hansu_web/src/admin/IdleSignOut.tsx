// Signs the admin out after IDLE_MINUTES without mouse, keyboard or touch activity, so a computer left unlocked
// doesn't stay signed in. A minute before, a notice offers to stay signed in. The server can't do this itself:
// HTTP Basic sends the password with every request and keeps no session to expire.
import { useEffect, useState } from 'react'
import { IDLE_WARNING_MS, idleTimeLeft, noteActivity, signOutIfIdle } from './api'

// Touch and pen come as pointer events too.
const ACTIVITY = ['pointerdown', 'pointermove', 'keydown', 'wheel'] as const

export default function IdleSignOut() {
  const [warning, setWarning] = useState(false)

  useEffect(() => {
    const check = () => {
      if (!signOutIfIdle()) setWarning(idleTimeLeft() <= IDLE_WARNING_MS)
    }
    const onActivity = () => {
      noteActivity()
      check()
    }
    const options = { capture: true, passive: true }
    ACTIVITY.forEach((type) => window.addEventListener(type, onActivity, options))
    // Timers pause while the computer sleeps and slow down in background tabs, so each check compares clock times.
    document.addEventListener('visibilitychange', check)
    const timer = window.setInterval(check, 1000)
    check()
    return () => {
      ACTIVITY.forEach((type) => window.removeEventListener(type, onActivity, options))
      document.removeEventListener('visibilitychange', check)
      window.clearInterval(timer)
    }
  }, [])

  if (!warning) return null
  return (
    <div className="idle-warning" role="alert">
      <p>You'll be signed out in 1 minute because nothing has happened for a while.</p>
      <button type="button" className="btn btn-sm" onClick={noteActivity}>Stay signed in</button>
    </div>
  )
}
