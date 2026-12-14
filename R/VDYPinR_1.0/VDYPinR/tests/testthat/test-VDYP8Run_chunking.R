# VDYP-1515: VDYP8Run sends inputs of any size to the backend in chunks of
# polygons, one chunk at a time or, with parallelChunks, several at once. The backend is replaced by the fake in
# helper-VDYP8Run_fakeBackend.R; test data is synthetic (FEATURE_ID 1 to 1000).

testthat::local_edition(3)
library(data.table)

# Records the backoff waits instead of sleeping.
mockBackoff <- function(env = parent.frame()) {
  waits <- new.env()
  waits$seconds <- numeric()
  testthat::local_mocked_bindings(
    backoffWait = function(seconds) waits$seconds <- c(waits$seconds, seconds),
    .env = env)
  waits
}

# Status function: `status` for the given attempts of the request holding
# `polygonId`, 200 otherwise.
failAttempts <- function(polygonId, status, attempts) {
  attempt <- 0
  function(requestNumber, polygonIds) {
    if (!(polygonId %in% polygonIds)) {
      return(200L)
    }
    attempt <<- attempt + 1
    if (attempt %in% attempts) status else 200L
  }
}

# ---- Happy path -------------------------------------------------------------

test_that("sends input at or below the limit as one request", {
  backend <- newFakeBackend()
  httr2::local_mocked_responses(backend$handler)

  result <- runVDYP8(fakePolygons(1:250), fakeLayers(1:250))

  expect_length(backend$calls, 1)
  expect_equal(requestPolygonIds(backend)[[1]], as.numeric(1:250))
  expect_equal(unique(result$yieldTable$FEATURE_ID), 1:250)
})

test_that("splits 1000 polygons into 4 requests of at most 300", {
  backend <- newFakeBackend()
  httr2::local_mocked_responses(backend$handler)

  runVDYP8(fakePolygons(1:1000), fakeLayers(1:1000))

  expect_equal(lengths(requestPolygonIds(backend)), c(300, 300, 300, 100))
  expect_equal(requestPolygonIds(backend),
               list(as.numeric(1:300), as.numeric(301:600),
                    as.numeric(601:900), as.numeric(901:1000)))
})

test_that("sends each chunk only after the previous one completes", {
  backend <- newFakeBackend()
  httr2::local_mocked_responses(backend$handler)

  runVDYP8(fakePolygons(1:1000), fakeLayers(1:1000))

  expect_equal(backend$events,
               c("start 1", "end 1", "start 2", "end 2",
                 "start 3", "end 3", "start 4", "end 4"))
  starts <- vapply(backend$calls, function(call) as.numeric(call$startTime), numeric(1))
  ends <- vapply(backend$calls, function(call) as.numeric(call$endTime), numeric(1))
  expect_true(all(starts[-1] >= ends[-length(ends)]))
})

test_that("sends every polygon in exactly one request", {
  backend <- newFakeBackend()
  httr2::local_mocked_responses(backend$handler)

  runVDYP8(fakePolygons(1:1000), fakeLayers(1:1000))

  sent <- unlist(requestPolygonIds(backend))
  expect_length(backend$calls, 4)
  expect_equal(sort(sent), as.numeric(1:1000))
  expect_false(anyDuplicated(sent) > 0)
})

test_that("aggregates yieldTable rows from every chunk in polygon order", {
  backend <- newFakeBackend()
  httr2::local_mocked_responses(backend$handler)

  result <- runVDYP8(fakePolygons(1:1000), fakeLayers(1:1000))

  expect_length(backend$calls, 4)
  expect_equal(nrow(result$yieldTable), 1000)
  expect_equal(result$yieldTable$FEATURE_ID, 1:1000)
})

test_that("aggregates warningTable and errorTable entries from every chunk", {
  backend <- newFakeBackend(warnPolygons = c("5", "305", "605", "905"),
                            failPolygons = c("10", "310", "610", "910"))
  httr2::local_mocked_responses(backend$handler)

  result <- runVDYP8(fakePolygons(1:1000), fakeLayers(1:1000))

  expect_length(backend$calls, 4)
  expect_equal(sort(as.numeric(result$warningTable$FEATURE_ID)), c(5, 305, 605, 905))
  expect_equal(result$warningTable$MESSAGE[order(as.numeric(result$warningTable$FEATURE_ID))],
               paste("Fake warning for polygon", c(5, 305, 605, 905)))
  expect_equal(sort(as.numeric(result$errorTable$FEATURE_ID)), c(10, 310, 610, 910))
  expect_equal(result$errorTable$MESSAGE[order(as.numeric(result$errorTable$FEATURE_ID))],
               paste("Fake error for polygon", c(10, 310, 610, 910)))
})

test_that("renumbers TABLE_NUM across chunks to unique values", {
  backend <- newFakeBackend()
  httr2::local_mocked_responses(backend$handler)

  result <- runVDYP8(fakePolygons(1:1000), fakeLayers(1:1000))

  # The fake numbers each request's tables from 1, one table per polygon, so
  # continuing the numbering in chunk order gives polygon n the number n.
  expect_length(backend$calls, 4)
  expect_equal(result$yieldTable$TABLE_NUM, 1:1000)
  expect_false(anyDuplicated(result$yieldTable$TABLE_NUM) > 0)
})

test_that("adds warnings and errors from a chunk with no yield table", {
  backend <- newFakeBackend(failPolygons = as.character(301:600),
                            warnPolygons = "450")
  httr2::local_mocked_responses(backend$handler)
  waits <- mockBackoff()

  result <- expect_no_error(runVDYP8(fakePolygons(1:1000), fakeLayers(1:1000)))

  expect_length(backend$calls, 4)
  expect_length(waits$seconds, 0)
  expect_equal(sort(as.numeric(result$errorTable$FEATURE_ID)), as.numeric(301:600))
  expect_equal(result$warningTable$FEATURE_ID, "450")
  expect_equal(unique(result$yieldTable$FEATURE_ID), c(1:300, 601:1000))
})

test_that("summary reports totals for all 1000 polygons", {
  backend <- newFakeBackend()
  httr2::local_mocked_responses(backend$handler)

  result <- runVDYP8(fakePolygons(1:1000), fakeLayers(1:1000))

  expect_length(backend$calls, 4)
  expect_equal(result$summary[3:5],
               c("Number of total polygons:                 1000",
                 "Number of processed polygons:             1000 (100%)",
                 "Number of successful simulated polygons:  1000 (100%)"))
  started <- as.POSIXct(sub(".*Simulation started at ", "", result$summary[1]))
  ended <- as.POSIXct(sub(".*Simulation ended at ", "", result$summary[2]))
  firstStart <- backend$calls[[1]]$startTime
  lastEnd <- backend$calls[[length(backend$calls)]]$endTime
  # The summary may show whole seconds only, so compare whole seconds.
  expect_lte(floor(as.numeric(started)), floor(as.numeric(firstStart)))
  expect_gte(floor(as.numeric(ended)), floor(as.numeric(lastEnd)))
})

test_that("metadata records the number of chunks and keeps method nonParallel", {
  backend <- newFakeBackend()
  httr2::local_mocked_responses(backend$handler)

  result <- runVDYP8(fakePolygons(1:1000), fakeLayers(1:1000))

  expect_equal(result$metadata$numberOfChunks, 4)
  expect_equal(result$metadata$method, "nonParallel")
})

test_that("aggregated result has the same element names and column types as a single request", {
  singleBackend <- newFakeBackend(warnPolygons = "5", failPolygons = "10")
  httr2::local_mocked_responses(singleBackend$handler)
  single <- runVDYP8(fakePolygons(1:250), fakeLayers(1:250))

  chunkedBackend <- newFakeBackend(warnPolygons = c("5", "305"), failPolygons = c("10", "310"))
  httr2::local_mocked_responses(chunkedBackend$handler)
  chunked <- runVDYP8(fakePolygons(1:1000), fakeLayers(1:1000))

  expect_length(singleBackend$calls, 1)
  expect_length(chunkedBackend$calls, 4)
  expect_equal(names(chunked), names(single))
  expect_equal(names(chunked$metadata), names(single$metadata))
  for (table in c("yieldTable", "warningTable", "errorTable")) {
    expect_equal(lapply(chunked[[table]], class), lapply(single[[table]], class))
  }
  for (element in c("summary", "errorReport", "logReport")) {
    expect_type(chunked[[element]], typeof(single[[element]]))
  }
})

test_that("honours a chunkSize argument", {
  backend <- newFakeBackend()
  httr2::local_mocked_responses(backend$handler)

  runVDYP8(fakePolygons(1:250), fakeLayers(1:250), chunkSize = 100)

  expect_equal(requestPolygonIds(backend),
               list(as.numeric(1:100), as.numeric(101:200), as.numeric(201:250)))
})

test_that("uses a 120 second request timeout by default", {
  backend <- newFakeBackend()
  httr2::local_mocked_responses(backend$handler)

  runVDYP8(fakePolygons(1:1000), fakeLayers(1:1000))

  expect_length(backend$calls, 4)
  expect_equal(vapply(backend$calls, function(call) call$timeoutMs, numeric(1)),
               rep(120000, 4))
})

test_that("honours a requestTimeout argument", {
  backend <- newFakeBackend()
  httr2::local_mocked_responses(backend$handler)

  runVDYP8(fakePolygons(1:1000), fakeLayers(1:1000), requestTimeout = 300)

  expect_length(backend$calls, 4)
  expect_equal(vapply(backend$calls, function(call) call$timeoutMs, numeric(1)),
               rep(300000, 4))
})

# ---- Boundaries -------------------------------------------------------------

test_that("sends exactly 300 polygons as one request", {
  backend <- newFakeBackend()
  httr2::local_mocked_responses(backend$handler)

  result <- runVDYP8(fakePolygons(1:300), fakeLayers(1:300))

  expect_equal(requestPolygonIds(backend), list(as.numeric(1:300)))
  expect_equal(unique(result$yieldTable$FEATURE_ID), 1:300)
})

test_that("sends 301 polygons as requests of 300 and 1", {
  backend <- newFakeBackend()
  httr2::local_mocked_responses(backend$handler)

  result <- runVDYP8(fakePolygons(1:301), fakeLayers(1:301))

  expect_equal(requestPolygonIds(backend), list(as.numeric(1:300), 301))
  expect_equal(unique(result$yieldTable$FEATURE_ID), 1:301)
})

test_that("keeps both layers of polygon 300 in the same request as the polygon", {
  backend <- newFakeBackend()
  httr2::local_mocked_responses(backend$handler)
  layers <- rbind(fakeLayers(1:301),
                  fakeLayers(300, levels = "2", vdyp7Layer = "V"))

  result <- runVDYP8(fakePolygons(1:301), layers)

  expect_length(backend$calls, 2)
  firstLayers <- as.numeric(backend$calls[[1]]$layerIds)
  expect_equal(sum(firstLayers == 300), 2)
  expect_equal(lapply(backend$calls[-1], function(call) as.numeric(call$layerIds)),
               list(301))
  expect_equal(result$yieldTable[FEATURE_ID == 300, LAYER_ID], c(1L, 2L))
})

test_that("sorts text FEATURE_IDs numerically", {
  backend <- newFakeBackend()
  httr2::local_mocked_responses(backend$handler)
  ids <- c("100", "9", "10")

  result <- runVDYP8(fakePolygons(ids), fakeLayers(ids), chunkSize = 2)

  expect_equal(lapply(backend$calls, function(call) call$polygonIds),
               list(c("9", "10"), "100"))
  expect_equal(result$yieldTable$FEATURE_ID, c(9L, 10L, 100L))
})

test_that("keeps layers with their polygon when FEATURE_ID types differ", {
  backend <- newFakeBackend()
  httr2::local_mocked_responses(backend$handler)

  runVDYP8(fakePolygons(as.character(1:301)), fakeLayers(1:301))

  expect_length(backend$calls, 2)
  for (call in backend$calls) {
    expect_setequal(as.numeric(call$layerIds), as.numeric(call$polygonIds))
  }
})

test_that("stops with an error when a polygon FEATURE_ID is not a number", {
  backend <- newFakeBackend()
  httr2::local_mocked_responses(backend$handler)

  expect_error(runVDYP8(fakePolygons(c("1", "2", "ABC")), fakeLayers(1:3)),
               "ABC")
  expect_length(backend$calls, 0)
})

test_that("stops with an error when a layer FEATURE_ID is not a number", {
  backend <- newFakeBackend()
  httr2::local_mocked_responses(backend$handler)

  expect_error(runVDYP8(fakePolygons(1:3), fakeLayers(c("1", "2", "ABC"))),
               "ABC")
  expect_length(backend$calls, 0)
})

test_that("sends text FEATURE_IDs as entered", {
  backend <- newFakeBackend()
  httr2::local_mocked_responses(backend$handler)
  ids <- c("100", "007", "10", "9")

  runVDYP8(fakePolygons(ids), fakeLayers(ids))

  expect_equal(backend$calls[[1]]$polygonIds, c("007", "9", "10", "100"))
  expect_equal(backend$calls[[1]]$layerIds, c("007", "9", "10", "100"))
})

test_that("stops with an error when the polygon file is empty", {
  backend <- newFakeBackend()
  httr2::local_mocked_responses(backend$handler)

  err <- tryCatch(runVDYP8(fakePolygons(integer()), fakeLayers(1:3)),
                  error = function(e) e)

  expect_length(backend$calls, 0)
  expect_s3_class(err, "error")
  expect_match(conditionMessage(err), "polyFile")
})

test_that("stops with an error when the layer file is empty", {
  backend <- newFakeBackend()
  httr2::local_mocked_responses(backend$handler)

  err <- tryCatch(runVDYP8(fakePolygons(1:3), fakeLayers(integer())),
                  error = function(e) e)

  expect_length(backend$calls, 0)
  expect_s3_class(err, "error")
  expect_match(conditionMessage(err), "layerFile")
})

test_that("skips a chunk whose polygons have no layer rows", {
  backend <- newFakeBackend()
  httr2::local_mocked_responses(backend$handler)

  result <- runVDYP8(fakePolygons(1:250), fakeLayers(c(1:100, 201:250)),
                     chunkSize = 100)

  expect_equal(requestPolygonIds(backend),
               list(as.numeric(1:100), as.numeric(201:250)))
  expect_equal(unique(result$yieldTable$FEATURE_ID), c(1:100, 201:250))
})

test_that("finishes when the last chunk has no layer rows", {
  backend <- newFakeBackend()
  httr2::local_mocked_responses(backend$handler)

  result <- expect_no_error(runVDYP8(fakePolygons(1:1000), fakeLayers(1:900)))

  expect_equal(requestPolygonIds(backend),
               list(as.numeric(1:300), as.numeric(301:600), as.numeric(601:900)))
  expect_equal(unique(result$yieldTable$FEATURE_ID), 1:900)
})

# ---- Invalid input ----------------------------------------------------------

test_that("rejects a chunkSize that is not a positive whole number", {
  backend <- newFakeBackend()
  httr2::local_mocked_responses(backend$handler)

  for (chunkSize in list(0, -1, 2.5, NA)) {
    expect_error(runVDYP8(fakePolygons(1:5), fakeLayers(1:5), chunkSize = chunkSize),
                 "chunkSize")
  }
  expect_length(backend$calls, 0)
})

test_that("rejects a requestTimeout that is not a positive number", {
  backend <- newFakeBackend()
  httr2::local_mocked_responses(backend$handler)

  for (requestTimeout in list(0, -1, NA)) {
    expect_error(runVDYP8(fakePolygons(1:5), fakeLayers(1:5), requestTimeout = requestTimeout),
                 "requestTimeout")
  }
  expect_length(backend$calls, 0)
})

# ---- Retries ----------------------------------------------------------------

test_that("retries a chunk after a 503 on its first attempt", {
  backend <- newFakeBackend(statusFor = failAttempts("301", 503L, attempts = 1))
  httr2::local_mocked_responses(backend$handler)
  waits <- mockBackoff()

  result <- expect_no_error(runVDYP8(fakePolygons(1:600), fakeLayers(1:600)))

  expect_equal(requestPolygonIds(backend),
               list(as.numeric(1:300), as.numeric(301:600), as.numeric(301:600)))
  expect_equal(unique(result$yieldTable$FEATURE_ID), 1:600)
})

test_that("retries on 429, 502, 504 and timeout", {
  for (status in list(429L, 502L, 504L, "timeout")) {
    backend <- newFakeBackend(statusFor = failAttempts("301", status, attempts = 1))
    httr2::local_mocked_responses(backend$handler)
    waits <- mockBackoff()

    result <- expect_no_error(runVDYP8(fakePolygons(1:600), fakeLayers(1:600)))

    expect_length(backend$calls, 3)
    expect_equal(unique(result$yieldTable$FEATURE_ID), 1:600)
  }
})

test_that("waits with exponential backoff starting at the request timeout", {
  backend <- newFakeBackend(statusFor = failAttempts("301", 503L, attempts = 1:2))
  httr2::local_mocked_responses(backend$handler)
  waits <- mockBackoff()

  expect_no_error(runVDYP8(fakePolygons(1:600), fakeLayers(1:600)))

  expect_length(backend$calls, 4)
  expect_equal(waits$seconds, c(120, 240))
})

test_that("bases the backoff on requestTimeout", {
  backend <- newFakeBackend(statusFor = failAttempts("301", 503L, attempts = 1:2))
  httr2::local_mocked_responses(backend$handler)
  waits <- mockBackoff()

  expect_no_error(runVDYP8(fakePolygons(1:600), fakeLayers(1:600), requestTimeout = 60))

  expect_length(backend$calls, 4)
  expect_equal(waits$seconds, c(60, 120))
})

test_that("stops after two retries", {
  backend <- newFakeBackend(statusFor = failAttempts("301", 503L, attempts = 1:10))
  httr2::local_mocked_responses(backend$handler)
  waits <- mockBackoff()

  expect_error(runVDYP8(fakePolygons(1:600), fakeLayers(1:600)))

  expect_equal(requestPolygonIds(backend),
               list(as.numeric(1:300), as.numeric(301:600),
                    as.numeric(301:600), as.numeric(301:600)))
  expect_equal(waits$seconds, c(120, 240))
})

test_that("does not retry 400, 401 or 500", {
  for (status in c(400L, 401L, 500L)) {
    backend <- newFakeBackend(statusFor = failAttempts("301", status, attempts = 1:10))
    httr2::local_mocked_responses(backend$handler)
    waits <- mockBackoff()

    expect_error(runVDYP8(fakePolygons(1:600), fakeLayers(1:600)))

    expect_equal(requestPolygonIds(backend),
                 list(as.numeric(1:300), as.numeric(301:600)))
    expect_length(waits$seconds, 0)
  }
})

# ---- Failure reporting ------------------------------------------------------

test_that("persistent failure error names the chunk and its FEATURE_ID range", {
  backend <- newFakeBackend(statusFor = failAttempts("301", 503L, attempts = 1:10))
  httr2::local_mocked_responses(backend$handler)
  mockBackoff()

  err <- expect_error(runVDYP8(fakePolygons(1:1000), fakeLayers(1:1000)))

  expect_match(conditionMessage(err), "chunk 2", ignore.case = TRUE)
  expect_match(conditionMessage(err), "\\b301\\b.*\\b600\\b")
})

test_that("persistent failure error states how many polygons completed", {
  backend <- newFakeBackend(statusFor = failAttempts("301", 503L, attempts = 1:10))
  httr2::local_mocked_responses(backend$handler)
  mockBackoff()

  err <- expect_error(runVDYP8(fakePolygons(1:1000), fakeLayers(1:1000)))

  expect_match(conditionMessage(err), "\\b300\\b")
  expect_match(conditionMessage(err), "complete", ignore.case = TRUE)
})

test_that("sends no further chunks after a chunk fails", {
  backend <- newFakeBackend(statusFor = failAttempts("301", 500L, attempts = 1:10))
  httr2::local_mocked_responses(backend$handler)
  mockBackoff()

  expect_error(runVDYP8(fakePolygons(1:1000), fakeLayers(1:1000)))

  expect_equal(requestPolygonIds(backend),
               list(as.numeric(1:300), as.numeric(301:600)))
})

# ---- Parallel chunks --------------------------------------------------------

test_that("prepares one chunk at a time by default", {
  backend <- newFakeBackend()
  httr2::local_mocked_responses(backend$handler)

  runVDYP8(fakePolygons(1:1000), fakeLayers(1:1000))

  expect_equal(lapply(backend$calls, function(call) call$chunksPrepared),
               list("chunk1", c("chunk1", "chunk2"),
                    c("chunk1", "chunk2", "chunk3"),
                    c("chunk1", "chunk2", "chunk3", "chunk4")))
})

test_that("sends chunks in waves of parallelChunks", {
  backend <- newFakeBackend()
  httr2::local_mocked_responses(backend$handler)

  runVDYP8(fakePolygons(1:1000), fakeLayers(1:1000), parallelChunks = 3)

  expect_equal(requestPolygonIds(backend),
               list(as.numeric(1:300), as.numeric(301:600),
                    as.numeric(601:900), as.numeric(901:1000)))
  wave1 <- c("chunk1", "chunk2", "chunk3")
  expect_equal(lapply(backend$calls, function(call) call$chunksPrepared),
               list(wave1, wave1, wave1, c(wave1, "chunk4")))
})

test_that("aggregates parallel chunks in polygon order", {
  backend <- newFakeBackend(warnPolygons = c("5", "305", "605", "905"),
                            failPolygons = c("10", "310", "610", "910"))
  httr2::local_mocked_responses(backend$handler)

  result <- runVDYP8(fakePolygons(1:1000), fakeLayers(1:1000), parallelChunks = 4)

  succeeded <- setdiff(1:1000, c(10, 310, 610, 910))
  expect_equal(result$yieldTable$FEATURE_ID, succeeded)
  expect_equal(result$yieldTable$TABLE_NUM, seq_along(succeeded))
  expect_setequal(as.numeric(result$warningTable$FEATURE_ID), c(5, 305, 605, 905))
  expect_equal(result$summary[4], "Number of processed polygons:             1000 (100%)")
})

test_that("gives the same result with and without parallelChunks", {
  sequentialBackend <- newFakeBackend(warnPolygons = "305", failPolygons = "610")
  httr2::local_mocked_responses(sequentialBackend$handler)
  sequential <- runVDYP8(fakePolygons(1:1000), fakeLayers(1:1000))

  parallelBackend <- newFakeBackend(warnPolygons = "305", failPolygons = "610")
  httr2::local_mocked_responses(parallelBackend$handler)
  parallel <- runVDYP8(fakePolygons(1:1000), fakeLayers(1:1000), parallelChunks = 2)

  for (element in c("yieldTable", "warningTable", "errorTable", "errorReport", "logReport")) {
    expect_equal(parallel[[element]], sequential[[element]])
  }
})

test_that("retries only the failed chunk of a wave, with one wait", {
  backend <- newFakeBackend(statusFor = failAttempts("301", 503L, attempts = 1))
  httr2::local_mocked_responses(backend$handler)
  waits <- mockBackoff()

  result <- runVDYP8(fakePolygons(1:1000), fakeLayers(1:1000), parallelChunks = 2)

  expect_equal(requestPolygonIds(backend),
               list(as.numeric(1:300), as.numeric(301:600), as.numeric(301:600),
                    as.numeric(601:900), as.numeric(901:1000)))
  expect_equal(waits$seconds, 120)
  expect_equal(result$yieldTable$FEATURE_ID, 1:1000)
})

test_that("retries every failed chunk of a wave together after one wait", {
  failing <- function(requestNumber, polygonIds) {
    if (requestNumber %in% 1:2) 503L else 200L
  }
  backend <- newFakeBackend(statusFor = failing)
  httr2::local_mocked_responses(backend$handler)
  waits <- mockBackoff()

  result <- runVDYP8(fakePolygons(1:600), fakeLayers(1:600), parallelChunks = 2)

  expect_equal(requestPolygonIds(backend),
               list(as.numeric(1:300), as.numeric(301:600),
                    as.numeric(1:300), as.numeric(301:600)))
  expect_equal(waits$seconds, 120)
  expect_equal(result$yieldTable$FEATURE_ID, 1:600)
})

test_that("sends no further waves after a chunk of a wave fails", {
  backend <- newFakeBackend(statusFor = failAttempts("301", 500L, attempts = 1:10))
  httr2::local_mocked_responses(backend$handler)
  mockBackoff()

  err <- expect_error(runVDYP8(fakePolygons(1:1000), fakeLayers(1:1000), parallelChunks = 2))

  expect_equal(requestPolygonIds(backend),
               list(as.numeric(1:300), as.numeric(301:600)))
  expect_match(conditionMessage(err), "chunk 2 of 4", ignore.case = TRUE)
  expect_match(conditionMessage(err), "300 of 1000 polygons completed")
})

test_that("names the chunk that failed for good, not one waiting for a retry", {
  status <- function(requestNumber, polygonIds) {
    if ("1" %in% polygonIds) 503L else if ("301" %in% polygonIds) 400L else 200L
  }
  backend <- newFakeBackend(statusFor = status)
  httr2::local_mocked_responses(backend$handler)
  waits <- mockBackoff()

  err <- expect_error(runVDYP8(fakePolygons(1:600), fakeLayers(1:600), parallelChunks = 2))

  expect_length(backend$calls, 2)
  expect_length(waits$seconds, 0)
  expect_match(conditionMessage(err), "chunk 2 of 2", ignore.case = TRUE)
  expect_match(conditionMessage(err), "HTTP 400")
})

test_that("accepts parallelChunks larger than the number of chunks", {
  backend <- newFakeBackend()
  httr2::local_mocked_responses(backend$handler)

  result <- runVDYP8(fakePolygons(1:250), fakeLayers(1:250), chunkSize = 100,
                     parallelChunks = 8)

  expect_length(backend$calls, 3)
  expect_equal(result$yieldTable$FEATURE_ID, 1:250)
})

test_that("skips chunks with no layer rows when sending in parallel", {
  backend <- newFakeBackend()
  httr2::local_mocked_responses(backend$handler)

  result <- runVDYP8(fakePolygons(1:400), fakeLayers(c(1:100, 301:400)),
                     chunkSize = 100, parallelChunks = 2)

  expect_equal(requestPolygonIds(backend),
               list(as.numeric(1:100), as.numeric(301:400)))
  expect_equal(backend$calls[[1]]$chunksPrepared, c("chunk1", "chunk4"))
  expect_equal(result$yieldTable$FEATURE_ID, c(1:100, 301:400))
})

test_that("metadata records parallelChunks and method parallel", {
  backend <- newFakeBackend()
  httr2::local_mocked_responses(backend$handler)

  result <- runVDYP8(fakePolygons(1:1000), fakeLayers(1:1000), parallelChunks = 2)

  expect_equal(result$metadata$method, "parallel")
  expect_equal(result$metadata$parallelChunks, 2)
  expect_equal(result$metadata$numberOfChunks, 4)
})

test_that("rejects a parallelChunks that is not a positive whole number", {
  backend <- newFakeBackend()
  httr2::local_mocked_responses(backend$handler)

  for (parallelChunks in list(0, -1, 2.5, NA, "2", c(1, 2))) {
    expect_error(runVDYP8(fakePolygons(1:5), fakeLayers(1:5), parallelChunks = parallelChunks),
                 "parallelChunks")
  }
  expect_length(backend$calls, 0)
})

test_that("accepts parallelChunks of 8, the limit", {
  backend <- newFakeBackend()
  httr2::local_mocked_responses(backend$handler)

  result <- runVDYP8(fakePolygons(1:900), fakeLayers(1:900), chunkSize = 100,
                     parallelChunks = 8)

  expect_length(backend$calls, 9)
  expect_equal(backend$calls[[1]]$chunksPrepared, paste0("chunk", 1:8))
  expect_equal(result$metadata$parallelChunks, 8)
})

test_that("rejects a parallelChunks above 8", {
  backend <- newFakeBackend()
  httr2::local_mocked_responses(backend$handler)

  for (parallelChunks in list(9, 100)) {
    expect_error(runVDYP8(fakePolygons(1:5), fakeLayers(1:5), parallelChunks = parallelChunks),
                 "parallelChunks must be at most 8", info = paste("parallelChunks =", parallelChunks))
  }
  expect_length(backend$calls, 0)
})

# ---- Temporary files --------------------------------------------------------

chunkFiles <- function(backend) {
  paths <- unlist(lapply(backend$calls, function(call) c(call$polygonPath, call$layerPath)))
  c(paths, unique(dirname(paths)))
}

test_that("deletes the temporary files of every chunk after an aggregated run", {
  backend <- newFakeBackend()
  httr2::local_mocked_responses(backend$handler)

  runVDYP8(fakePolygons(1:1000), fakeLayers(1:1000))

  expect_length(backend$calls, 4)
  expect_false(any(file.exists(chunkFiles(backend))))
})

test_that("deletes chunk files even when saveIntermediate is TRUE", {
  backend <- newFakeBackend()
  httr2::local_mocked_responses(backend$handler)

  runVDYP8(fakePolygons(1:1000), fakeLayers(1:1000), saveIntermediate = TRUE)

  expect_length(backend$calls, 4)
  expect_false(any(file.exists(chunkFiles(backend))))
})

test_that("deletes chunk files when the run stops with an error", {
  backend <- newFakeBackend(statusFor = failAttempts("301", 500L, attempts = 1:10))
  httr2::local_mocked_responses(backend$handler)
  mockBackoff()

  expect_error(runVDYP8(fakePolygons(1:1000), fakeLayers(1:1000)))

  expect_length(backend$calls, 2)
  expect_false(any(file.exists(chunkFiles(backend))))
})

# ---- Integration ------------------------------------------------------------

test_that("projects more than 300 polygons against the dev API", {
  skip_if_not(identical(Sys.getenv("VDYPINR_LIVE_TESTS"), "true"),
              "Set VDYPINR_LIVE_TESTS=true to run against the dev API")

  # 61 copies of the 5 example polygons, each copy with its own FEATURE_IDs.
  example <- exampledata_VDYP7()
  copies <- 61
  originalIds <- example$polygons$FEATURE_ID
  newId <- function(ids, copy) match(ids, originalIds) + (copy - 1) * length(originalIds)
  polyfile <- rbindlist(lapply(seq_len(copies), function(copy) {
    copy(example$polygons)[, FEATURE_ID := newId(FEATURE_ID, copy)]
  }))
  layerfile <- rbindlist(lapply(seq_len(copies), function(copy) {
    copy(example$layers)[, FEATURE_ID := newId(FEATURE_ID, copy)]
  }))

  result <- suppressMessages(
    VDYP8Run(polyFile = polyfile,
             layerFile = layerfile,
             BaseRESTAPIURL = "https://vdyp.dev.api.gov.bc.ca/api/v8/",
             apiKey = Sys.getenv("VDYPINR_API_KEY"),
             utilTable = utilTableGenerator(all = 17.5, askForConfirm = FALSE),
             timeSeries = "age",
             startTime = 0,
             endTime = 250,
             timeIncrement = 5,
             projVolume = TRUE,
             projBySpecies = FALSE))

  expect_equal(nrow(polyfile), 305)
  coveredIds <- union(as.numeric(result$yieldTable$FEATURE_ID),
                      as.numeric(result$errorTable$FEATURE_ID))
  expect_setequal(coveredIds, polyfile$FEATURE_ID)
  expect_match(result$summary[3], "\\b305$")
})
