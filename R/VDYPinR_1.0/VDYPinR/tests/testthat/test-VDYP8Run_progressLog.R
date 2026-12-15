# The backend's progress log reports counts in a summary line such as
# "Processing summary: 254 polygons processed + 46 skipped = 300 seen"
# instead of "Polygons Processed: 300". All data is synthetic.

# Wraps a fake backend so that each response holds the current progress log
# format: skipped polygons are the ones the backend fails.
newSummaryLogBackend <- function(failPolygons = character()) {
  backend <- newFakeBackend(failPolygons = failPolygons)
  fakeHandler <- backend$handler
  backend$handler <- function(req) {
    resp <- fakeHandler(req)
    ids <- backend$calls[[length(backend$calls)]]$polygonIds
    skipped <- sum(ids %in% failPolygons)
    dir <- tempfile("summaryLog")
    dir.create(dir)
    on.exit(unlink(dir, recursive = TRUE), add = TRUE)
    zipPath <- file.path(dir, "in.zip")
    writeBin(resp$body, zipPath)
    files <- zip::zip_list(zipPath)$filename
    zip::unzip(zipPath, exdir = dir)
    writeLines(c("projection-HCSV-fake: starting projection (type HCSV)",
                 sprintf("Processed %d polygons...", length(ids)),
                 sprintf("Processing summary: %d polygons processed + %d skipped = %d seen",
                         length(ids) - skipped, skipped, length(ids)),
                 "projection-HCSV-fake: completing projection (type HCSV); duration: 5ms"),
               file.path(dir, "ProgressLog.txt"))
    outPath <- file.path(dir, "out.zip")
    zip::zip(outPath, files = files, root = dir, mode = "cherry-pick")
    httr2::response(status_code = 200L,
                    headers = list(`Content-Type` = "application/zip"),
                    body = readBin(outPath, "raw", file.size(outPath)))
  }
  backend
}

test_that("summary counts processed polygons from the processing summary line", {
  backend <- newSummaryLogBackend(failPolygons = "2")
  httr2::local_mocked_responses(backend$handler)

  result <- runVDYP8(fakePolygons(1:5), fakeLayers(1:5), chunkSize = 3)

  expect_length(backend$calls, 2)
  expect_equal(result$summary[3:5],
               c("Number of total polygons:                 5",
                 "Number of processed polygons:             4 (80%)",
                 "Number of successful simulated polygons:  4 (80%)"))
})
