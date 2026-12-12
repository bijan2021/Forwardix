# Forwardix

Before committing, review the staged diff and run the relevant checks. Keep credentials, signing keys, real bank message samples, local build tools, and generated APKs out of Git.

Commit each completed, verified project change. Push the commit to `origin` on `main` when working on that branch, unless the user asks to keep the change local. The local post-commit hook does this automatically when enabled. Verify the remote received the commit and report any failure. Do not force-push.
