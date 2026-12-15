# Test helpers for VDYP8Run: synthetic input and a fake VDYP8 backend.
#
# The fake backend is installed with httr2::local_mocked_responses(). For each
# request it reads the HCSV-Polygon and HCSV-Layers CSV files of the multipart
# body and returns a ZIP that holds YieldTable.csv, ErrorLog.txt and
# ProgressLog.txt for those polygons. All data is synthetic.

# Polygon rows for the given FEATURE_IDs (numeric or text).
fakePolygons <- function(ids) {
  data.table::data.table(FEATURE_ID = ids,
                         MAP_ID = "093A001",
                         POLYGON_NUMBER = seq_along(ids),
                         ORG_UNIT = "DXX",
                         BEC_ZONE_CODE = "IDF",
                         REFERENCE_YEAR = 2000L)
}

# Layer rows for the given FEATURE_IDs, one primary layer per FEATURE_ID.
# Pass levels = "2" (with vdyp7Layer = "V") to build veteran layers.
fakeLayers <- function(ids, levels = "1", vdyp7Layer = "P") {
  data.table::data.table(FEATURE_ID = ids,
                         MAP_ID = "093A001",
                         POLYGON_NUMBER = seq_along(ids),
                         LAYER_LEVEL_CODE = levels,
                         VDYP7_LAYER_CD = vdyp7Layer,
                         SPECIES_CD_1 = "PL",
                         SPECIES_PCT_1 = 100,
                         EST_AGE_SPP1 = 50L,
                         EST_HEIGHT_SPP1 = 15)
}

# Builds a fake backend.
#
# failPolygons: FEATURE_IDs (as text) that the backend reports with an error
#               and leaves out of the yield table.
# warnPolygons: FEATURE_IDs (as text) that the backend reports with a warning.
# statusFor:    function(requestNumber, polygonIds) returning 200, another
#               HTTP status code, or "timeout" for a curl timeout.
#
# The fake answers requests one at a time, also when VDYP8Run sends several at
# once, so tests observe parallel chunks through the chunk files prepared before
# a request starts (`chunksPrepared` of each call), not through timing.
#
# The returned environment records each request in `calls` and the start and
# end of each request, in order, in `events`. Install it with
# httr2::local_mocked_responses(backend$handler).
newFakeBackend <- function(failPolygons = character(),
                           warnPolygons = character(),
                           statusFor = function(requestNumber, polygonIds) 200L) {
  backend <- new.env()
  backend$calls <- list()
  backend$events <- character()

  backend$handler <- function(req) {
    n <- length(backend$calls) + 1
    backend$events <- c(backend$events, paste("start", n))
    on.exit(backend$events <- c(backend$events, paste("end", n)), add = TRUE)

    polyPath <- req$body$data[["HCSV-Polygon"]]$path
    layerPath <- req$body$data[["HCSV-Layers"]]$path
    poly <- readFakeCsv(polyPath)
    layer <- readFakeCsv(layerPath)

    call <- list(number = n,
                 startTime = Sys.time(),
                 endTime = NULL,
                 polygonIds = poly$FEATURE_ID,
                 layerIds = layer$FEATURE_ID,
                 polygonPath = polyPath,
                 layerPath = layerPath,
                 timeoutMs = req$options$timeout_ms,
                 # Chunk folders that hold input files when this request starts.
                 chunksPrepared = sort(basename(dirname(Sys.glob(
                   file.path(dirname(dirname(polyPath)), "chunk*", "polyfile.csv"))))))
    backend$calls[[n]] <- call
    on.exit(backend$calls[[n]]$endTime <- Sys.time(), add = TRUE)

    status <- statusFor(n, poly$FEATURE_ID)
    if (identical(status, "timeout")) {
      return(fakeTimeout())
    }
    if (status != 200L) {
      return(httr2::response(status_code = status))
    }
    fakeProjectionResponse(poly, layer, failPolygons, warnPolygons)
  }
  backend
}

# Reads a CSV that VDYP8Run wrote, keeping every value as text.
readFakeCsv <- function(path) {
  if (is.null(path) || !file.exists(path) || file.size(path) == 0) {
    return(data.frame(FEATURE_ID = character()))
  }
  utils::read.csv(path, colClasses = "character", na.strings = character())
}

# The condition httr2 returns when curl reaches its timeout.
fakeTimeout <- function() {
  rlang::error_cnd(class = c("httr2_failure", "httr2_error"),
                   message = "Failed to perform HTTP request.",
                   parent = rlang::error_cnd(class = c("curl_error_operation_timedout",
                                                      "curl_error"),
                                             message = "Timeout was reached"))
}

# A successful projection response for the polygons of one request.
fakeProjectionResponse <- function(poly, layer, failPolygons, warnPolygons) {
  ids <- poly$FEATURE_ID
  succeeded <- ids[!(ids %in% failPolygons) & ids %in% layer$FEATURE_ID]

  yieldRows <- lapply(seq_along(succeeded), function(tableNum) {
    id <- succeeded[tableNum]
    polyLayers <- layer[layer$FEATURE_ID == id, , drop = FALSE]
    data.frame(TABLE_NUM = tableNum,
               FEATURE_ID = id,
               MAP_ID = polyLayers$MAP_ID,
               POLYGON_ID = polyLayers$POLYGON_NUMBER,
               LAYER_ID = polyLayers$LAYER_LEVEL_CODE,
               PROJECTION_YEAR = 2050L,
               PRJ_TOTAL_AGE = 100L,
               PRJ_VOL_WS = 250.5)
  })

  errorLog <- c(sprintf("093A001 (Rcrd ID: %s) P - W Fake warning for polygon %s",
                        ids[ids %in% warnPolygons], ids[ids %in% warnPolygons]),
                sprintf("093A001 (Rcrd ID: %s) P - E Fake error for polygon %s",
                        ids[ids %in% failPolygons], ids[ids %in% failPolygons]))
  progressLog <- c("Fake projection started",
                   paste0("Polygons Processed: ", length(ids)))

  dir <- tempfile("fakeBackend")
  dir.create(dir)
  on.exit(unlink(dir, recursive = TRUE), add = TRUE)
  files <- c("ErrorLog.txt", "ProgressLog.txt")
  writeLines(errorLog, file.path(dir, "ErrorLog.txt"))
  writeLines(progressLog, file.path(dir, "ProgressLog.txt"))
  if (length(yieldRows) > 0) {
    utils::write.csv(do.call(rbind, yieldRows), file.path(dir, "YieldTable.csv"),
                     row.names = FALSE)
    files <- c("YieldTable.csv", files)
  }
  zipPath <- file.path(dir, "results.zip")
  zip::zip(zipPath, files = files, root = dir, mode = "cherry-pick")

  httr2::response(status_code = 200L,
                  headers = list(`Content-Type` = "application/zip"),
                  body = readBin(zipPath, "raw", file.size(zipPath)))
}

# Runs VDYP8Run with fixed test settings; extra arguments override them.
runVDYP8 <- function(polyFile, layerFile, ...) {
  args <- utils::modifyList(
    list(polyFile = polyFile,
         layerFile = layerFile,
         utilTable = utilTableGenerator(all = 17.5, askForConfirm = FALSE),
         BaseRESTAPIURL = "https://vdyp.example.test/api/v8/",
         apiKey = "",
         timeSeries = "age",
         startTime = 0,
         endTime = 250,
         timeIncrement = 5,
         projBySpecies = FALSE),
    list(...))
  suppressMessages(do.call(VDYP8Run, args))
}

# FEATURE_IDs of each request, as numbers.
requestPolygonIds <- function(backend) {
  lapply(backend$calls, function(call) as.numeric(call$polygonIds))
}
