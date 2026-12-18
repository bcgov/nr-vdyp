# VDYP API guide

The Variable Density Yield Projection (VDYP) API produces yield predictions for unmanaged British Columbia forest stands.
You send a polygon file, a layer file and projection parameters. The API runs the projection and returns a ZIP file that
holds the yield table.

| | |
| --- | --- |
| Endpoint | `POST https://vdyp.api.gov.bc.ca/api/v8/projection/hcsv` |
| Authentication | API key, in the `X-API-KEY` header |
| Request | `multipart/form-data` |
| Response | ZIP file |
| Reference | [OpenAPI description](https://openapi.apps.gov.bc.ca/?url=https://raw.githubusercontent.com/bcgov/nr-vdyp/main/docs/api/vdyp-openapi.json) ([source](vdyp-openapi.json)) |

## Get an API key

1. Open the [API Directory](https://api.gov.bc.ca/devportal/api-directory) and find **Variable Density Yield Projection
   API**.
2. Request access, and keep the key you receive. You send it with every request.

Treat the key like a password. Do not put it in source code, in a URL or in a web page. The examples below read it from
an environment variable named `VDYP_API_KEY`.

## Run your first projection

1. Download the sample [polygon file](https://raw.githubusercontent.com/bcgov/nr-vdyp/main/backend/src/test/resources/test-data/hcsv/vdyp7-comparison-test/VDYP7_INPUT_POLY.csv)
   and [layer file](https://raw.githubusercontent.com/bcgov/nr-vdyp/main/backend/src/test/resources/test-data/hcsv/vdyp7-comparison-test/VDYP7_INPUT_LAYER.csv).
   They describe one polygon.
2. Save these parameters as `parameters.json` in the same folder:

   ```json
   {
     "outputFormat": "CSVYieldTable",
     "ageStart": 0,
     "ageEnd": 250,
     "ageIncrement": 25,
     "selectedExecutionOptions": [
       "forwardGrowEnabled",
       "doEnableProgressLogging",
       "doEnableErrorLogging"
     ],
     "excludedExecutionOptions": ["doIncludeProjectionFiles"],
     "utils": [{ "speciesName": "PL", "utilizationClass": "7.5+" }]
   }
   ```

3. Send the request with one of the examples below.

The API returns status `201` and a ZIP file. `YieldTable.csv` in the ZIP file has a header row and 11 rows, one for every
25 years from age 0 to age 250.

### curl

```bash
curl --fail-with-body \
  -H "X-API-KEY: $VDYP_API_KEY" \
  -F "Projection Parameters=<parameters.json;type=application/json" \
  -F "HCSV-Polygon=@VDYP7_INPUT_POLY.csv;type=text/csv" \
  -F "HCSV-Layers=@VDYP7_INPUT_LAYER.csv;type=text/csv" \
  -o vdyp-output.zip \
  https://vdyp.api.gov.bc.ca/api/v8/projection/hcsv
```

If the request fails, `vdyp-output.zip` holds the error message as text.

### Python

```python
import os
import requests

with (
    open("parameters.json", "rb") as parameters,
    open("VDYP7_INPUT_POLY.csv", "rb") as polygons,
    open("VDYP7_INPUT_LAYER.csv", "rb") as layers,
):
    response = requests.post(
        "https://vdyp.api.gov.bc.ca/api/v8/projection/hcsv",
        headers={"X-API-KEY": os.environ["VDYP_API_KEY"]},
        files={
            "Projection Parameters": (None, parameters, "application/json"),
            "HCSV-Polygon": ("polygons.csv", polygons, "text/csv"),
            "HCSV-Layers": ("layers.csv", layers, "text/csv"),
        },
        timeout=130,
    )

if response.status_code != 201:
    raise SystemExit(f"{response.status_code}: {response.text}")

with open("vdyp-output.zip", "wb") as output:
    output.write(response.content)
```

### R

```r
library(httr2)

request("https://vdyp.api.gov.bc.ca/api/v8/projection/hcsv") |>
  req_headers_redacted("X-API-KEY" = Sys.getenv("VDYP_API_KEY")) |>
  req_body_multipart(
    "Projection Parameters" = curl::form_data(
      paste(readLines("parameters.json"), collapse = "\n"),
      type = "application/json"
    ),
    "HCSV-Polygon" = curl::form_file("VDYP7_INPUT_POLY.csv", type = "text/csv"),
    "HCSV-Layers" = curl::form_file("VDYP7_INPUT_LAYER.csv", type = "text/csv")
  ) |>
  req_timeout(130) |>
  req_perform(path = "vdyp-output.zip")
```

## Build a request

Send all three form fields. The names are case sensitive, and the first one contains a space.

| Form field | Content type | Contents |
| --- | --- | --- |
| `Projection Parameters` | `application/json` | The [parameters](#parameters). |
| `HCSV-Polygon` | `text/csv` | The polygon file, with one row for each polygon. |
| `HCSV-Layers` | `text/csv` | The layer file, with one row for each layer. |

To check your parameters and files without running the growth model, add `?trialRun=true` to the URL. The yield table in
the ZIP file is then empty.

### Input files

The user manual describes every column and its valid values:

- [Polygon file](../user-manual/04-projection-inputs.md#polygon-file): 43 columns.
- [Layer file](../user-manual/04-projection-inputs.md#layer-file): 38 columns.
- [How the two files fit together](../user-manual/04-projection-inputs.md#how-the-two-files-fit-together).

These rules prevent the most common problems:

- Include the header row, and keep the columns in the documented order. The API reads columns by position, not by name.
- Sort both files by `FEATURE_ID`, smallest first.
- Give each polygon its own `FEATURE_ID`, and each layer of a polygon its own `LAYER_LEVEL_CODE`.

### Parameters

Give a start (`ageStart` or `yearStart`) and an end (`ageEnd` or `yearEnd`) for the yield table. All other parameters are
optional.

| Parameter | Default | Description |
| --- | --- | --- |
| `ageStart`, `ageEnd` | None | The first and last total age in the yield table. `ageStart` is 0 to 600, and `ageEnd` is 1 to 2000. |
| `yearStart`, `yearEnd` | None | The first and last calendar year in the yield table, from 1400 to 3250. If you also give an age range, the table holds only the rows that are in both ranges. |
| `ageIncrement` | 1 | The number of years between rows, from 1 to 350. |
| `forceYear` | None | A calendar year that the table must include. You can use it without a start and an end. |
| `outputFormat` | `CSVYieldTable` | `CSVYieldTable`, `YieldTable` (formatted text) or `TextReport` (a report). |
| `selectedExecutionOptions` | See below | Options to turn on, in addition to the defaults. |
| `excludedExecutionOptions` | None | Options to turn off. Ignored when `selectedExecutionOptions` is empty or missing. |
| `utils` | `12.5+` for every group | The minimum diameter at breast height (DBH) reported for each species group: `4.0+`, `7.5+`, `12.5+`, `17.5+` or `22.5+`, in centimetres. |
| `reportTitle` | Blank | The title shown in the text formats. |
| `progressFrequency` | `1000` | How often the progress log records progress: `never`, `polygon`, `mapsheet` or a number of polygons. |

These are the most useful options:

| Option | On by default | Effect |
| --- | --- | --- |
| `forwardGrowEnabled` | Yes | Projects forward from the reference year. |
| `backGrowEnabled` | No | Projects backward from the reference year. Without it, rows before the reference year have an age and a dominant height but no yields. |
| `doIncludeProjectedMOFVolumes` | Yes | Includes B.C. Ministry of Forests volumes. |
| `doIncludeProjectedCFSBiomass` | No | Adds Canadian Forest Service (CFS) biomass. Uses fixed DBH limits and ignores `utils`. |
| `doIncludeSpeciesProjection` | No | Adds volumes for each species. |
| `doIncludeSecondarySpeciesDominantHeightInYieldTable` | No | Adds the dominant height of the secondary species. |
| `doSummarizeProjectionByLayer` | Yes | Includes a table for each layer. |
| `doSummarizeProjectionByPolygon` | No | Adds a table that summarizes each polygon. |
| `doIncludePolygonRecordIdInYieldTable` | No | Adds the `POLYGON_ID` column. |
| `doForceReferenceYearInclusionInYieldTables` | No | Includes the reference year of each polygon. |
| `doForceCurrentYearInclusionInYieldTables` | No | Includes the current year. |
| `doEnableErrorLogging` | No | Adds `ErrorLog.txt`, which lists polygons with problems. **Recommended.** |
| `doEnableProgressLogging` | No | Adds `ProgressLog.txt`, which summarizes the run. |
| `doIncludeProjectionFiles` | Yes | Adds the intermediate files of each polygon. Exclude it if you need only the yield table. |

The OpenAPI description lists more options, including those that control the contents of a `TextReport`.

## Read the results

| File in the ZIP file | Contents |
| --- | --- |
| `YieldTable.csv`, `YieldTable.txt` or `YieldReport.txt` | The yield table. The name depends on `outputFormat`. |
| `ErrorLog.txt` | The settings used, and the messages for each polygon. Included with `doEnableErrorLogging`. |
| `ProgressLog.txt` | A summary of the run. Included with `doEnableProgressLogging`. |
| `parameters.json` | The parameters you sent. |
| `<FEATURE_ID>-<type>-<name>` | Intermediate files. Included with `doIncludeProjectionFiles`. |

The user manual describes [the yield table columns](../user-manual/06-projection-outputs.md#the-csv-yield-table) and
[the error log](../user-manual/06-projection-outputs.md#alert-log), which it calls the Alert Log.

**A status of `201` does not mean that every polygon was projected.** If a polygon has a problem, the API records it in
the error log and projects the other polygons. Always check `ErrorLog.txt`.

## Limits

- **Polygons**: by default, up to 300 in each request. The API rejects a larger file with status `400`.
- **Time**: the gateway stops waiting after 125 seconds without a response. Set the timeout of your client to at least
  130 seconds.

For larger inputs, split the polygons into several requests and send them one at a time. Keep all layers of a polygon in
the same request. Wide age ranges take longer, so reduce `ageEnd` if you do not need the later ages.

## Solve problems

| Status | Cause | What to do |
| --- | --- | --- |
| `400` | A parameter is not valid, an input file is missing, or there are too many polygons. | Read the response body, which describes each problem. |
| `401` | The API key is missing or not valid. | Check the `X-API-KEY` header. |
| `404` | The URL or the method is wrong. | Send a `POST` request to the endpoint above. |
| `500` | The service could not complete the projection. | Check that you sent the `Projection Parameters` field. If the problem continues, [open an issue](https://github.com/bcgov/nr-vdyp/issues). |
| `504` | The projection took too long. | Send fewer polygons in each request. |

If the parameters are not valid, the response body is JSON:

```json
{
  "@type": "http://vdyp.nrs.gov.bc.ca/v8/validationMessageListResource",
  "messages": [
    {
      "@type": "http://vdyp.nrs.gov.bc.ca/v8/validationMessageResource",
      "kind": "MISSING_START_CRITERIA",
      "message": "At least one of \"ageStart\" or \"yearStart\" must be given",
      "messageTemplate": "At least one of \"ageStart\" or \"yearStart\" must be given",
      "messageArguments": []
    }
  ]
}
```

When you ask for help, include the parameters and the error log. Do not include your API key.
