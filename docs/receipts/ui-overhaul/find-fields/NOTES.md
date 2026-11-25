# Find fields with no model on the phone

The path the Pixel walk took: no on device model, Cloud help on, age and country answered. Find fields shows What goes up,
and after Send the fields are filled.

| What | File |
| --- | --- |
| 393 dp: What goes up, then the filled fields, light and dark | `android-393.png` |
| 320 dp with a true 200% text size, the same | `android-320-text200.png` |

What these pictures prove, and what they do not: they come from the unit test run with a stand in model. The stand in does
not turn the answer schema into the model's schema, so the pictures look the same before and after the fix. The proof of
the fix is `CloudSchemaTest`, which runs the real conversion: it failed on `f2_fields` and `f5_pairs` and passes now. One
try on a real phone is still needed.

Seen in these pictures and not changed here (both are on main too):

- At 320 dp with 200% text the model name is cut at the right edge of What goes up.
- What goes up offers "Do not ask again for this kind of text" for Find fields. The app's rule says it must not for Find
  fields, the description draft and the batch compare: the sheet works out its own answer and does not ask that rule.
