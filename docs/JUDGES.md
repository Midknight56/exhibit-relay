# Testing Exhibit Relay

Exhibit Relay turns a box of objects and their paper intake cards into a checked museum register.

## Open it

- Web. Open https://exhibit-relay.web.app in Chrome on a computer or phone.
- Android. Use Android 8 or newer. See **Install on Android** below.
- iPhone. Open the web link in Safari. To run the iPhone app, there is no TestFlight link. Build the app from this repo on a Mac with Xcode, as **iPhone** in README.md.

## Logins

No login is needed for this walk.

## Install on Android

1. Download the signed APK from the entry's file upload. An APK is the Android app file.
2. Open it from the download notice or from **Files**, then **Downloads**.
3. If Android asks, press **Settings** and turn on **Allow from this source**. Go back and open the file again.
4. Press **Install**, then **Open**. The first card says “From a box to a register.”

## Test steps (web)

1. Take the tour. The first card says “From a box to a register.” Press **Next** twice. The third card says “Find what is wrong.”
2. Set up your workspace. Press **Start**. Enter `Harbour museum` in **Workspace name**. Keep `year.lot.item` in **Numbering pattern**. Press **Start**. You are at **Home**.
3. Type the first card. Press **Add cards**, then **Type**. Paste these five lines into **Card text**, then press **Save card**.
   ```
   2026.14.3
   Brass ship compass
   Received 20 November 2026
   Given by Ada Moreau
   Shelf B2
   ```
4. Mark the donor line. Press **Mark the donor line** and tick `Given by Ada Moreau`. Press **Mark the donor line** again to close the list.
5. Find the fields and approve the card. Press **Find fields in card text**. If this browser has no built in model, **What goes up** opens: press **Cloud help**, answer **Are you 18 or older?** and **Where do you live?**, press **Continue**, read the exact text that would go up, and press **Send**. Each field shows **Words on the card** under it. If the page says “Some fields could not be filled. Type what the card says.”, type `2026.14.3` in **Number** and `Brass ship compass` in **Object name**. If **Date received** is empty, enter `20 November 2026` on the first card. Press **Approve card**.
6. Read the sources. Press **View sources**. Look for the card lines and any fields that say **No value recorded**. Press **Home**.
7. Type a second card with a near same number. Press **Add cards**, then **Type**. Paste these three lines, press **Save card**, then fill **Number** and **Object name** from the card. Leave **Date received** empty and press **Approve card**.
   ```
   2026-014-03
   Compass in a wooden box
   Shelf B2
   ```
8. Give the second record a new number. Press **Home**. **Duplicates to check** shows 1. Press it. Both numbers are under **Similar numbers**. Press **Give new number**. Under **Record**, choose `2026-014-03 and Compass in a wooden box`. Enter `2026.14.4` in **New number**. Press **Save**. The page says “No duplicates to check.”
9. Draft a description and approve the record. Press **Home**, **Register**, then `2026.14.3`. Press **Draft description**. **What goes up** says “Cloud help is off. Turn it on to send this.” If you turned on **Cloud help** in step 5, it offers **Send** instead. Press **Not now** to draft on this device. Read the **Draft** and press **Approve**. If the page says “No usable description came back.”, this browser has no built in model: press **Draft description** again, then **Cloud help**. Answer **Are you 18 or older?** and **Where do you live?**, press **Continue**, read the exact text that would go up, and press **Send**.
10. Put both objects on a shelf. Press **Home**, then **Locations**. Enter `Shelf B2` in **Place name** and press **Add place**. Under **Object record**, choose `2026.14.3`. Under **Move to**, choose `Shelf B2`. Press **Move**. Do the same for `2026.14.4`.
11. Check what is still unknown. Press **Home**. **Unknowns** shows 1. Press it. `Compass in a wooden box` has **No date** and **No donor line**.
12. Bring in an old list. Download https://exhibit-relay.web.app/old-register.csv. Press **Home**, **Register**, then **Import**. Choose the file under **Choose CSV file**. Press **Preview**. Check for “Rows ready to import: 2” and “Rows to fix: 3”. Each row to fix says why. Press **Import**.
13. Export the register. Press **Back**. The register lists four records. Press **Export CSV**. The file has each record's number, name, description and place name. It holds no donor line.
14. Read the history. Press **History**. Every approval, move, new number and import is listed.
15. Look through More. Press **More** and check that **Cloud help** is off, unless you turned it on in step 5. Open **What goes up**, then press **Back**. Open **Ledger**, then press **Back**.

## What each AI path shows

| Path | When | What you see |
| --- | --- | --- |
| On the device | Chrome has its built in model, or the Android phone has one | **Find fields in card text** fills the fields. **Draft description** with **Not now** writes a draft. The answer shows **On this device**. |
| In the cloud | **Cloud help** is on and you press **Send** | **What goes up** shows the exact text that would leave the device, with the marked donor line removed. |
| No model and no signal | The app cannot read the card | Type the fields from the card. **Approve card** saves them on this device. |
| Ledger | Any time | **More**, then **Ledger** shows which side answered and what is waiting. |

Open **More**, then **On device model** to check your device. Press **Get the model** if offered.

## What the app refuses

- A field value that is not on the card. Type `Silver pocket watch` in **Object name** on the first card and press **Approve card**. The page says “That value does not match the words on the card.” Nothing is saved.
- A row with no number, a number used twice in the file, or a place that does not exist. Step 12 lists all three. Nothing is dropped without a reason.
- A draft description that adds a number or date that is not in the record.

## Android and iPhone

On Android, follow the web steps with these changes. You can edit **Words on the card** under each field. Open **History** from **Home**.

10. Press **Home**, **Locations**, then **Add place**. Enter `Shelf B2` in **Place name** and press **Save**. Under **Object record**, choose **Brass ship compass**. Under **Move to**, choose **Shelf B2** and press **Move**. Repeat for **Compass in a wooden box**.
11. Press **Home**, then **Unknowns**. The count is 1. **Compass in a wooden box** has **No date** and **No donor line**.
12. Download the old register file linked in web step 12. Press **Home**, **Register**, then **Import**. Press **Choose CSV file** and select the downloaded file. Press **Preview**. Check for **Rows ready to import: 2** and **Rows to fix: 3**. Press **Import**.
13. Press **Back** to return to **Register**. Check that it lists four records. Press **Export CSV** and choose where to share or save the file. The file gives each record's number, name, description and place name. It holds no donor line.

- iPhone. Use the web steps above in Safari. If the browser has no built in model, type the fields: for the first compass enter `2026.14.3`, `Brass ship compass` and `20 November 2026` in **Date received**, so **Unknowns** shows 1 at step 11.
