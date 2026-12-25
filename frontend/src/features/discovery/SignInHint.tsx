import { Link, useLocation } from 'react-router'
import { copy } from '../../copy/en'
import { signInHref } from '../../lib/redirect'

// One line for a visitor who is not signed in: more games show once signed in (Game visibility design section 7).
// "Sign in" links to the login page and back to this same page, filters and view included.
export default function SignInHint() {
  const { pathname, search } = useLocation()
  return (
    <p className="text-base">
      <Link
        to={signInHref(pathname, search)}
        className="inline-flex min-h-11 items-center font-extrabold text-action underline focus-visible:outline-3 focus-visible:outline-offset-2 focus-visible:outline-action"
      >
        {copy.discovery.signInHintLink}
      </Link>
      {copy.discovery.signInHintRest}
    </p>
  )
}
