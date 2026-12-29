# Plan: move sign-in to an OpenID Connect provider

Status: planned on 28 December 2026. Phase 1 built on 29 December 2026. Reciplease's own
passkeys (sign-up, sign-in and linking) were removed the same day, ahead of phases 3 and 4;
their stored data is still to be dropped.

Replace Reciplease's own sign-in (Google, GitHub and passkeys) with OpenID Connect (OIDC). Any
provider works; the one used in production is [Pocket ID](https://pocket-id.org), which signs
people in with passkeys. The notes on accounts and groups below are about it.

## What changes and what stays

| Changes | Stays |
| --- | --- |
| How a person proves who they are | Reciplease user ids, houses, roles, recipes, pantry |
| Where accounts are created and recovered | Reciplease's own access and refresh tokens |
| Login page and linked accounts in Settings | House API keys (so the Home Assistant integration) |
| | The LLM queue callback |
| | Google Health linking, including its Google OAuth client |

A Reciplease user is already separate from the identities linked to it (`user_identities`, keyed
`<provider>:<providerId>`). Moving someone is linking one more identity, with provider `oidc` and
the OIDC `sub` as the provider id. **No data migration is needed**, and the existing link flow
(`linkToken` on `POST /api/auth/exchange`) does it.

## Before starting

- Pocket ID is running, reachable from the internet and backed up.
- A group `reciplease` exists, and the Reciplease client in Pocket ID admits it and `household`.
  Other Pocket ID clients must not admit `reciplease`.
- Everyone who should keep access is listed, and knows they will need a Pocket ID account.

## Trade-offs to accept

- Creating and recovering accounts becomes the Pocket ID admin's job. Google and GitHub users
  could recover on their own.
- Reciplease passkeys cannot be transferred (they belong to Reciplease's domain). People register
  a new one in Pocket ID.
- A house invite is no longer enough for a new person: they need a Pocket ID account first.
- Sign-in depends on the provider's server. Sessions already open keep working as long as the backend
  is up.
- Removing someone from Pocket ID does not end their Reciplease session. Delete their refresh
  tokens too.

## Phases

Each phase ships on its own and can be reverted. Nothing is deleted until the last.

### 1. Add the new sign-in, for linking only

Frontend (`reciplease-nextjs`) only:

- Add a NextAuth OIDC provider with id `oidc` in `src/lib/auth-options.ts`: discovery from the
  issuer, scopes `openid email profile`, PKCE and state checks, `providerAccountId` from `sub`.
  Environment variables `OIDC_ISSUER`, `OIDC_CLIENT_ID`, `OIDC_CLIENT_SECRET` and the optional
  `OIDC_NAME` for the button (where the web app is hosted, and local). Left out unless the first
  three are set.
- Callback URL at the provider: `<site>/api/auth/callback/oidc`.
- Add `oidc` to `ALL_PROVIDERS` in `src/components/LinkedAccounts.tsx`.
- **Keep it off the login page.** Signing in with an identity that is not linked creates a new,
  empty account.

Tests: `auth-options`, `LinkedAccounts`, and
a Cucumber scenario in the backend: a user with a house links `oidc`, signs in with it and sees
the same house.

### 2. Everyone links

- Each person signs in as before, then Settings, then links the new account.
- Then add the button to the login page, first in the list, with the old buttons still there.
- Anyone who ended up with an empty second account gets "identity conflict" when linking: remove
  that empty account's `oidc` identity, then link again.
- Anyone who cannot sign in the old way: add the `user_identities` document for them by hand.
- Done when every user who belongs to a house has an `oidc` identity. Never match accounts by
  email: Pocket ID addresses are not verified.

### 3. New accounts come only from the new sign-in

- Remove "Create an account with a passkey" from the login page, and `/api/passkey/signup/**` from
  the backend (controller and anonymous filter chain). That endpoint is open to anyone, so hiding
  the button is not enough.
- Remove the Google and GitHub buttons from the login page.
- Invites: send a Pocket ID sign-up link (group `reciplease` only, one use) along with the house
  invite. `/invite/[code]` then signs them in with `oidc`.
- Do not give Reciplease a Pocket ID API key to automate this: a key that can create sign-up links
  can put them in any group.

### 4. Remove the old sign-in

- Frontend: `GoogleProvider`, `GithubProvider`, `google-onetap`, the passkey provider,
  `src/lib/passkey.ts`, the Google Identity Services script, and their tests.
- Backend: `PasskeyController`, `PasskeyConfig`, the WebAuthn repositories and documents, their
  settings (`reciplease.webauthn.*`) and tests.
- Data, after a tested backup, through a Mongock change: drop `passkey_credentials` and
  `webauthn_challenges`, and delete `google:`, `github:` and `passkey:` identities.
- Keep `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET`: Google Health uses them.
- Delete the GitHub OAuth app.

## To check before phase 1

- The web app's server side can reach Pocket ID's token and discovery addresses through
  Cloudflare.
- Signing in works on the colour e-ink tablet, by passkey or by approving from a phone.
- How deploy previews behave: their changing addresses will not match a registered callback URL.
- `sub` for a person stays the same after their Pocket ID account is edited or restored from
  backup.
