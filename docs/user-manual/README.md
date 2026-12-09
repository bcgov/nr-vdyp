# VDYP user manual

This manual explains how to use the Variable Density Yield Projection (VDYP) web application to create, run and manage projections and read their results. It is written for standard users of the application: forestry analysts and inventory and timber supply users. It describes the application as a standard user sees it.

## Contents

1. [Introduction](01-introduction.md)
2. [Getting started](02-getting-started.md)
3. [Managing projections](03-managing-projections.md)
4. [Projection inputs](04-projection-inputs.md)
5. [Projection parameters](05-projection-parameters.md)
6. [Projection outputs](06-projection-outputs.md)
7. [Batch projections](07-batch-projections.md)
8. [Troubleshooting and FAQ](08-troubleshooting.md)
9. [Glossary](09-glossary.md)

## About this folder

The `vdyp-user-manual` Claude skill (`.claude/skills/vdyp-user-manual/`) writes and refreshes the chapters from the application code and the documentation in this repository. Do not edit the screenshots by hand: the capture scripts in `frontend/scripts/user-manual/` write them.

| File | Contents |
| --- | --- |
| `NN-name.md` | The chapters, in the order of the list above. |
| `images/` | Screenshots captured from the local stack. |
| `screenshots.json` | The screenshot manifest: what each screenshot shows, how it is captured, and the chapter that uses it. |
| `open-items.md` | Questions and conflicts found while writing the manual. Not part of the manual. |
| `manual-state.json` | The commit the manual was last checked against. |
| `vdyp-user-manual.pdf` | The manual as one PDF, built from the chapters. |
| `CONTRIBUTING.md` | How to run the skill, the screenshot capture and the PDF build. |
