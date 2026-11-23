# Exhibit Relay runs at $0

## Which Firebase project, and why

Exhibit Relay lives in the Firebase project `hybrid-ios-proof-mk`, display name "Exhibit Relay", web address
https://exhibit-relay.web.app (a second hosting site in that project; `firebase.json` names it). A new project could
not be made: on 23 Nov 2026 both `exhibit-relay` and `exhibit-relay-mk` failed with "The project cannot be created
because you have exceeded your allotted project quota." The account's old iOS proof project was reused instead; its
old iOS proof app stays in it, unused. Its state before the change is in the kit,
`docs/receipts/exhibit-relay-project-before-2026-11-23.txt`. Always deploy with `--project hybrid-ios-proof-mk`.

## No billing account

The project is on the Spark plan with no billing account linked. The kit `billing_gate --project hybrid-ios-proof-mk`
passed on 23 Nov 2026 (`cloudbilling v1 projects/hybrid-ios-proof-mk/billingInfo`, `billingEnabled: false`), before
any change and after. With no billing account there is nothing to charge. Past a free limit a call is refused
(HTTP 429), never billed. FP below means the Firebase pricing and quota pages as quoted in the build plan
`EXHIBIT-RELAY-FIREBASE-PLAN.md`.

## Cloud model calls, read from this project

`python tools/read_quotas.py hybrid-ios-proof-mk` in the kit, 23 Nov 2026 (Service Usage, generativelanguage free tier):

| Model | Requests a minute | Requests a day |
| --- | --- | --- |
| gemini-3.5-flash-lite | 15 | 500 |
| gemini-3.8-flash | 5 | 20 |
| gemini-4-hydrogen | 5 | 20 |

Per signed in person: 20 AI Logic requests a minute (consumer quota override, all 44 region buckets read back 20).
AI Logic needs a signed in person (`trafficFilter.firebaseAuthRequired: true`) and an App Check token (ENFORCED).

## The sums

| Piece | Free allowance | Exhibit Relay use | Result |
| --- | --- | --- | --- |
| On device reads (card picture, card fields, short description) | runs on the device's own chip | no cloud call | $0 |
| Cloud calls (description drafts, batch compare, field fallback) | 500 + 20 + 20 a day on the heavy list | a box of 6 cards: 6 drafts + 1 batch = 7 | 540 / 7 = about 77 boxes a day, then 429; drafts wait and code duplicate groups stay |
| Firestore writes | 20,000 a day (FP) | about 54 per box of 6 | about 370 boxes a day |
| Firestore reads | 50,000 a day (FP) | about 2,000 per full sync of a 500 record register | about 25 full syncs a day |
| Firestore storage | 1 GiB (FP) | under 10 KB a card | about 100,000 cards |
| App Check web (reCAPTCHA Enterprise) | 10,000 assessments a month (FP) | one per token, token life 3600 s | about 10,000 browser hours a month |
| App Check Android (Play Integrity) | 10,000 calls a day (FP) | one per token, token life 3600 s | free tier only |
| Auth (guest and Google) | 50,000 monthly active people (FP) | | $0 |
| Remote Config | 100,000 fetches a day (FP) | one per start | $0 |
| Cloud Storage, Cloud Functions | need a paid plan (FP) | not used | card pictures stay on the device |

## The check that runs

The kit `billing_gate` (it reads `projectId` from `kit.gates.json`) fails if a billing account is ever linked. Run it
again before submit.

Not verified: what reCAPTCHA Enterprise does past 10,000 assessments a month on a project with no billing account.
