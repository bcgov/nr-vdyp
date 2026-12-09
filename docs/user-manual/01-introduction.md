# Introduction

This chapter explains what the Variable Density Yield Projection (VDYP) web application does, what it is for, and how this manual is organized. Read it first if you are new to VDYP.

## What VDYP is

VDYP provides yield predictions for unmanaged British Columbia stands. In VDYP, a stand is represented by a polygon: a mapped area of forest with its own inventory attributes and one or more layers. Each layer holds one or more species, each with its percentage of the layer.

The VDYP web application lets you describe polygons, set the options for a projection, run it, and read or download the results. You can describe the stand in one of two ways:

- **Manual Input**: you enter the description of one stand on screen.
- **File Upload**: you attach a polygon file and a layer file that describe one or more polygons.

The application saves each projection in your list. When you run a projection, it runs in the background, and the projection list shows its status. A projection grows each polygon forwards in time, or backwards in time, and produces yield tables: tables of projected values by age or by year. A projection also produces logs that record the progress of the run and any problems found in the inputs.

## Intended use

VDYP is intended to produce yield predictions for unmanaged British Columbia stands, for use in inventory and timber supply applications. An [unmanaged stand](09-glossary.md) is one that develops without silvicultural intervention, such as planting, thinning, spacing, fertilization or scheduled harvesting.

Use the web application to:

- project the yield of a single stand that you describe on screen;
- project many polygons at once from inventory files;
- view, print and download the yield tables and logs that a projection produces.

## Limitations

The application has these limitations:

- VDYP is intended for unmanaged stands. Its results are accurate only for stands that have not been managed.
- You see and manage only the projections you created. Other users cannot see your projections in their list.
- Projections are kept for 30 days after their last update. After that, they expire and are removed. See [Expiration](03-managing-projections.md#expiration).
- The application checks your inputs and parameters against fixed rules and ranges before it runs a projection. [Projection inputs](04-projection-inputs.md#common-validation-messages) and [Projection parameters](05-projection-parameters.md#about-parameters) list them.
- Debug Mode is limited to projections with very few polygons. See [Debug Log](06-projection-outputs.md#debug-log).

## About this manual

This manual is for standard users of the VDYP web application: forestry analysts and inventory and timber supply users. It covers the web application only, as a standard user sees it. It does not cover other ways of running VDYP, or how the system is built.

The manual has these chapters:

1. [Introduction](01-introduction.md): what VDYP is, what it is for, and its limitations.
2. [Getting started](02-getting-started.md): how to sign in, find your way around the application window, and sign out.
3. [Managing projections](03-managing-projections.md): how to use the projection list to create, open, duplicate, cancel and delete projections.
4. [Projection inputs](04-projection-inputs.md): how to describe stands by Manual Input or File Upload, and the rules each input must meet.
5. [Projection parameters](05-projection-parameters.md): the options that control what a projection reports and how.
6. [Projection outputs](06-projection-outputs.md): how to read the yield table and the logs, and how to print and download results.
7. [Batch projections](07-batch-projections.md): how to run a projection, what each status means, and how to follow a projection while it runs.
8. [Troubleshooting and FAQ](08-troubleshooting.md): common problems, their causes and solutions, and answers to frequent questions.
9. [Glossary](09-glossary.md): the terms this manual uses.
