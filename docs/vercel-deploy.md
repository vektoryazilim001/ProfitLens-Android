# ProfitLens web deployment

The Vercel project is `profitlens-web-public`, in the VektörHub team. Its project root is `web`. The workflow in `.github/workflows/vercel-web-deploy.yml` bypasses the currently unavailable GitHub/Vercel repository integration and deploys from GitHub Actions.

## One-time setup

1. Create a Vercel access token scoped to the VektörHub team and the ProfitLens project.
2. In GitHub repository **Settings → Secrets and variables → Actions → New repository secret**, add:
   - `VERCEL_TOKEN`: the Vercel access token.
3. In GitHub repository **Settings → Environments**, create an environment named `production`.
4. Add a required reviewer to the `production` environment and restrict deployment branches to `main`. This makes production promotion wait for an explicit approval.
5. Merge the existing PR chain from the leaf upward: PR #3, then PR #2, then PR #1. The deployment workflow becomes active on the default `main` branch after that chain is merged.

The workflow already contains the verified Vercel team and project IDs and pins Vercel CLI to `69.10.0`. Do not paste the Vercel token into ChatGPT or commit it.

## Deployment behavior

On changes under `web/` merged to `main`, GitHub Actions:
1. Uses the Playwright end-to-end checks that already passed on the pull request before merge.
2. Checks whether `VERCEL_TOKEN` is configured; if it is missing, deployment steps are skipped cleanly and the existing live site is left untouched.
3. Pulls the production Vercel project settings and installs web dependencies.
4. Builds the web app from the `web` directory.
5. Creates a staged production deployment without assigning the live domain.
6. Checks that the staged page returns HTML containing the ProfitLens title.
7. Promotes that same tested deployment to the production domain, after the `production` environment approval.

The workflow does not deploy the Android APK. Android release signing is handled separately by [release-signing.md](release-signing.md).

If the token secret or production environment is not configured, deployment will not proceed. The current manually created live deployment remains untouched until the workflow is activated and approved.
