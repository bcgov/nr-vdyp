# Style and terminology

The readers are forestry analysts and inventory and timber supply users. They know forestry; they are not developers. Write so that they can find a task, follow it, and understand the result, on the first reading.

## Plain language

- Address the reader as "you". Use the active voice and the present tense.
- Keep sentences short: aim for 20 words or fewer. Keep paragraphs to four sentences or fewer, one idea each.
- Use everyday words: "use" not "utilize", "start" not "initiate", "about" not "approximately".
- Spell out an abbreviation the first time each chapter uses it, for example "diameter at breast height (DBH)". VDYP itself needs no expansion after chapter 01.
- Do not use contractions, em dashes, Latin abbreviations ("e.g.", "i.e.", "etc.", "via"), slang or emojis.
- Use Canadian spelling in the manual's own text (for example "metres", "colour"). Quote user interface text exactly as shown, even where it uses other spelling.

## Procedures

- Write a task as a numbered list, one action per step, in the order the user performs it.
- Start each step with a verb: "Select **Run Projection**."
- Say what happens after a step when the user needs to know it: "The projection status changes to **Queued**."
- Put conditions before the action: "If the projection is running, select **Cancel**."

## User interface text

- Show labels of buttons, menus, fields, tabs, panels and statuses in bold, exactly as the application shows them: **New Projection**, **Species Information**, **Ready**.
- Quote messages the application shows in quotation marks, exactly, without the bold: "Percentages must add up to 100%".
- Use "select" for clicking or tapping, "enter" for typing into a field, and "choose" for picking from a list.

## Code formatting

Use code formatting only for text the user types into a file or a field exactly, and for file and column names: `VDYP7_INPUT_POLY.csv`, `FEATURE_ID`, `NA`. Never use it for user interface labels.

## Headings, tables and links

- Use sentence case in headings ("Running a projection"). A user interface name in a heading keeps its capitals as the application shows them ("Report Settings").
- Use heading levels 1 to 3 only. Level 1 is the chapter title, and each chapter has exactly one.
- Give every table a header row. Keep cells short; put explanations in the text before the table.
- Link between chapters with relative links, `[Projection statuses](07-batch-projections.md#projection-statuses)`. The anchor is the heading in lower case, with spaces replaced by hyphens and punctuation removed.
- Do not link to repository source files, VDYP7 material or other external pages. Links to files outside the manual become plain text in the PDF.

## Terminology

- Use the terms in `docs/domain/glossary.md`, with the same meaning, every time. Do not switch between synonyms ("projection", not also "job" or "run").
- When the user interface labels a thing differently from the glossary, use the label in bold when telling the user what to select, use the glossary term in explanations, and record an open item of kind `Glossary`.
- Use the user interface names for statuses, actions and logs: **Duplicate** (not "copy"), **Alert Log** (not "error log").
- Say "an administrator" only when explaining a projection cancelled by an administrator.

## Content

- Describe only behaviour the code confirms. Where the code does not confirm something, leave it out of the text and record an open item.
- Do not describe administrator features, screens or roles.
- Do not describe the inner workings of the batch service: partition or chunk sizes, thread counts, NATS or other queueing between replicas, progress update intervals, internal time-outs or storage. Describe only what the user sees.
- Do not mention, cite or link to VDYP7 or its documentation. File and column names the application requires (for example `VDYP7_INPUT_POLY.csv`) are allowed, in code formatting.
- Do not state a value that can differ between environments unless its production value is confirmed. Configuration values in `backend/src/main/resources/application.properties` can be overridden by the deployment (`charts/app/values-*.yaml`, `.deployer.yml`); check for an override, and record an open item when the production value is not confirmed.
- Do not name people, real projects or real stands. Use the sample projections the screenshots show.
