#' The function is to run VDYP8 in R environment
#'
#' @description This function is to prepare two input files (\code{polyFile} and \code{layerFile});
#'              to prepare VDYP configuration and cmd file; to run VDYP8; and load VDYP8 output into
#'              R environment. 
#'
#' @param polyFile data.frame or data.table, The poly file for VDYP8 run.
#'
#' @param layerFile data.frame or data.table, The layer file for VDYP8 run.
#'
#' @param utilTable data.frame or data.table,
#'                  The table contains utilization level for 16 species groups. It can be generated
#'                  using \code{\link{utilTableGenerator}}.
#'
#' @param BaseRESTAPIURL character, Specifies where your you are accessing VDYP8 REST API.
#'
#' @param apiKey character, Specifies the API key for accessing VDYP8 REST API via API Gateway.
#'
#' @param timeSeries character, Specifies time series for the simulation from
#'                              either \code{age}, \code{year} or \code{NULL}.
#'                              If \code{NULL}, forceYear must be specified.
#'
#' @param startTime integer, Specifies the time to start simulation.
#'
#' @param endTime integer, Specifies the time to terminate simulation.
#'
#' @param timeIncrement integer, Specifies the time interval to summary simulation results.
#'                     Default is \code{10} years.
#' @param backward logical, Whether want to do backward simulation. Default is \code{TRUE}.
#' @param forward logical, Whether want to do forward simulation. Default is \code{TRUE}.
#' @param allowBatphsub logical, Whether to allow Batphsub. (what is this), Default is \code{FALSE}.
#' @param yTableIncProjMode logical, Whether want to use proj mode to run simulation. Default is \code{TRUE}.
#' @param yTableIncAge logical, Whether want to include age column in yield table. Default is \code{TRUE}.
#' @param yTableIncYear logical, Whether want to include Year column in yield table. Default is \code{TRUE}.
#' @param yTableIncPolyID logical, Whether yield table include polygon id. Default is \code{TRUE}.
#' @param forceYear numeric, Specifies the force year, so that it can be included in yield table.
#' @param forceRefYear logical, Whether want to include reference year in yield table. Default is \code{TRUE}.
#' @param forceCrtYear logical, Whether want to include current year in yield table. Default is \code{FALSE}.
#' @param secondarySpcHt logical, Whether want to project secondary species height in yield table. Default is \code{FALSE}.
#' @param projByLayer logical, Whether allow projection summarized by layer???. Default is \code{TRUE}.
#' @param projBySpecies logical, Whether allow projection summarized by species. Default is \code{TRUE}.
#' @param projVolume logical, whether allow the output include volume. Default is \code{TRUE}.
#' @param projBiomass logical, whether allow the output include biomass. Default is \code{FALSE}.
#' @param logFile logical, whether output meta data. Default is \code{FALSE}.
#' @param saveIntermediate logical, whether output the intermediate files from VDYP projection Default is \code{FALSE}.
#' @param chunkSize integer, The most polygons sent to VDYP8 in one request. Default is \code{300}.
#' @param requestTimeout numeric, The timeout in seconds for each request. Default is \code{120}.
#'
#' @return a list that contains
#'         1) simulated stand yield table (equivalent to \code{-o} in VDYP7 console);
#'         2) processing message (equivalent to \code{-e} in VDYP7 console);
#'         3) log message (equivalent to \code{-l} in VDYP7 console);
#'         4) may contain log message from core module (equivalent to \code{-v7log} in VDYP7 console);
#'         5) metadata to run the simulation (cmd file and console specifications)
#'
#' @importFrom data.table data.table ':='
#' @importFrom fs dir_copy
#' @importFrom jsonlite toJSON
#' @importFrom httr2 request
#' @importFrom curl form_data
#' @note 1) when the projBiomass = T, the unitilization level will be overwritten. And the volume and biomass
#'          summaries will be derived using the new unitilization level.
#'            AC   --> 12.5
#'            AT   --> 12.5
#'            B    --> 17.5
#'            C    --> 17.5
#'            D    --> 12.5
#'            E    --> 12.5
#'            F    --> 17.5
#'            H    --> 17.5
#'            L    --> 12.5
#'            MB   --> 12.5
#'            PA   --> 12.5
#'            PL   --> 12.5
#'            PW   --> 12.5
#'            PY   --> 12.5
#'            S    --> 17.5
#'            Y    --> 17.5
#'
#'
#' @export
#' @docType methods
#' @rdname VDYP8Run
#' @seealso see \code{\link{VDYP7Save}} to save results; \code{\link{VDYP7RunParallel}} to run VDYP7 parallel.
#'          see \code{\link{VDYP7Debug}} to turn on debug mode.
#' @author Peter Minter
VDYP8Run <- function(polyFile,
                     layerFile,
                     utilTable,
                     BaseRESTAPIURL = "https://vdyp.api.gov.bc.ca/api/v8/projection/hcsv?trialRun=false",
                     apiKey = "",
                     timeSeries,
                     startTime,
                     endTime,
                     timeIncrement = 10,
                     backward = TRUE,
                     forward = TRUE,
                     allowBatphsub = FALSE,
                     yTableIncProjMode = TRUE,
                     yTableIncAge = TRUE,
                     yTableIncYear = TRUE,
                     yTableIncPolyID = TRUE,
                     forceYear = NULL, #
                     forceRefYear = TRUE,
                     forceCrtYear = FALSE,
                     secondarySpcHt = FALSE,
                     projByLayer = TRUE,
                     projBySpecies = TRUE,
                     projVolume = TRUE,
                     projBiomass = FALSE,
                     logFile = FALSE,
                     saveIntermediate = FALSE,
                     chunkSize = 300,
                     requestTimeout = 120){
  if(length(chunkSize) != 1 || !is.numeric(chunkSize) || is.na(chunkSize) ||
     chunkSize < 1 || chunkSize != round(chunkSize)){
    stop("chunkSize must be a positive whole number.")
  }
  if(length(requestTimeout) != 1 || !is.numeric(requestTimeout) || is.na(requestTimeout) ||
     requestTimeout <= 0){
    stop("requestTimeout must be a positive number of seconds.")
  }
  if(projByLayer == FALSE){
    stop("projByLayer must be TRUE, otherwise no yield table will be produced.")
  }
  if(projBySpecies == TRUE & projBiomass == TRUE){
    warning("Biomass can not be projected by species. If you want volume by species, please specify projBiomass as FALSE.")
  } # Yingbing will check whether the logFile = ture can trigger warning message.
  if(projBySpecies == TRUE & logFile == TRUE){
    warning("Projection by species can not be produced when logFile is set as TRUE.")
  } # Yingbing will check whether the logFile = ture can trigger warning message.
  polyFile <- data.table(polyFile)
  layerFile <- data.table(layerFile)
  if(nrow(polyFile) == 0){
    stop("polyFile is empty: there are no polygons to project.")
  }
  if(nrow(layerFile) == 0){
    stop("layerFile is empty: there are no layers to project.")
  }
  # FEATURE_ID is sorted and matched by its numeric value, also when it is text.
  # The values are sent to VDYP8 as entered.
  polyIds <- featureIdAsNumber(polyFile$FEATURE_ID, "polyFile")
  layerIds <- featureIdAsNumber(layerFile$FEATURE_ID, "layerFile")
  polyOrder <- order(polyIds)
  polyFile <- polyFile[polyOrder]
  polyIds <- polyIds[polyOrder]
  layerOrder <- order(layerIds, layerFile$LAYER_LEVEL_CODE)
  layerFile <- layerFile[layerOrder]
  layerIds <- layerIds[layerOrder]
  systemtime_start <- Sys.time()
  ## prepare a temp folder to save input data
   temppath1 <- tempdir()
  ##temppath1 <- "C:/VDYP7inR/examples/tempfolder"
  makedir <- TRUE
  folderindex <- 1
  while (makedir) {
    temppath <- file.path(temppath1, folderindex)
    if(!dir.exists(temppath)){
      dir.create(temppath)
      makedir <- FALSE
    } else {
      folderindex <- folderindex+1
    }
  }
  # The temporary files of every chunk are removed, whether the run succeeds or fails.
  on.exit(unlink(temppath, recursive = TRUE), add = TRUE)

  paramFileLocation <- file.path(temppath, "parameters.json")
  totalNumberOfFeature <- length(unique(polyFile$FEATURE_ID))
  
  #Build JSON
  jsonArr <- list()
  
  #Execution options
  flags = c(backward, 
            forward, 
            forceRefYear, 
            forceCrtYear,
            allowBatphsub,
            yTableIncPolyID,
            yTableIncProjMode,
            projByLayer,
            projBySpecies,
            projVolume,
            secondarySpcHt,
            projBiomass,
            TRUE,
            TRUE,
            logFile,
            saveIntermediate,
            saveIntermediate
            )
  executionOptions = c("backGrowEnabled", 
                       "forwardGrowEnabled", 
                       "doForceReferenceYearInclusionInYieldTables", 
                       "doForceCurrentYearInclusionInYieldTables",
                       "doAllowBasalAreaAndTreesPerHectareValueSubstitution",
                       "doIncludePolygonRecordIdInYieldTable",
                       "doIncludeProjectionModeInYieldTable",
                       "doSummarizeProjectionByLayer",
                       "doIncludeSpeciesProjection",
                       "doIncludeProjectedMOFVolumes",
                       "doIncludeSecondarySpeciesDominantHeightInYieldTable",
                       "doIncludeProjectedCFSBiomass",
                       "doEnableProgressLogging",
                       "doEnableErrorLogging",
                       "doEnableDebugLogging",
                       "doSaveIntermediateFiles",
                       "doIncludeProjectionFiles"
                       )
  jsonArr[["selectedExecutionOptions"]] <- executionOptions[flags]
  jsonArr[["excludedExecutionOptions"]] <- executionOptions[!flags]
  
  #These two parameters appear unsupported in VDYP8 at this time.
  #if(yTableIncAge){yTableIncAgeInd <- "Yes"} else {yTableIncAgeInd <- "No"}
  #if(yTableIncYear){yTableIncYearInd <- "Yes"} else {yTableIncYearInd <- "No"}
  # Need to add support later if necessary
  
  # TODO Some special cases about the yield table.... leaving for now, request Text Yield Table in the certain conditions
  if(logFile | projBiomass){
    yieldtableoption <- "YieldTable"
    yieldtableformat <- "txt"
  } else {
    yieldtableoption <- "CSVYieldTable"
    yieldtableformat <- "csv"
  }
  jsonArr[["outputFormat"]] <- yieldtableoption
  
  #Utilization Level logic
  utilTable[, .(
    speciesName = SP0,
    utilizationClass = paste0(as.character(util), "+")
  )] -> utilTable_mapped
  jsonArr[["utils"]] <- utilTable_mapped
  
  if(!is.null(timeSeries)){
    timeStart <- paste0(timeSeries,"Start");
    timeEnd <- paste0(timeSeries,"End");
    jsonArr[[timeStart]] <- startTime
    jsonArr[[timeEnd]] <- endTime
  }
  else{
    # Do I pass anything in in this case?
  }
  jsonArr[["ageIncrement"]] <- timeIncrement

  if(!is.null(forceYear)){
    jsonArr[["forceYear"]] <- forceYear
  }

  jsonArr[["selectedDebugOptions"]] = as.list("doIncludeDebugTimestamps","doIncludeDebugEntryExit","doIncludeDebugIndentBlocks","doIncludeDebugRoutineNames")
  
  json  <- jsonlite::toJSON(jsonArr, pretty = TRUE, auto_unbox = TRUE)
  writeLines(json, paramFileLocation)
  
  endpoint <- paste0(BaseRESTAPIURL, "projection/hcsv")
  # Error statuses are handled by performChunkRequest, so they do not raise errors here.
  baseRequest <- httr2::request(endpoint) |>
    httr2::req_url_query(trialRun = "false") |>
    httr2::req_timeout(seconds = requestTimeout) |>
    httr2::req_headers(`X-API-KEY` = apiKey) |>
    httr2::req_error(is_error = function(resp) FALSE)

  projection <- projectInChunks(polyFile = polyFile,
                                polyIds = polyIds,
                                layerFile = layerFile,
                                layerIds = layerIds,
                                chunkSize = chunkSize,
                                baseRequest = baseRequest,
                                json = json,
                                requestTimeout = requestTimeout,
                                temppath = temppath,
                                yieldtableformat = yieldtableformat,
                                projVolume = projVolume,
                                projBiomass = projBiomass,
                                logFile = logFile)
  yieldTable <- projection$yieldTable
  errorReport <- projection$errorReport
  logReport <- projection$logReport
  vdyp7log <- projection$vdyp7log
  processNumberOfFeature <- projection$processNumberOfFeature
  numberOfChunks <- projection$numberOfChunks

  processNumberOfFeature_line <- paste0(processNumberOfFeature,
                                        " (", round(100*processNumberOfFeature/totalNumberOfFeature, 1), "%)")
  success_line <- paste0(length(unique(yieldTable$FEATURE_ID)),
                         " (", round(100*length(unique(yieldTable$FEATURE_ID))/totalNumberOfFeature, 1), "%)")
  
  message("    Number of total polygons:                 ", totalNumberOfFeature, "\n",
          "    Number of processed polygons:             ", processNumberOfFeature_line, "\n",
          "    Number of successful simulated polygons:  ", success_line, "\n")
  systemtime_end <- Sys.time()
  
  summarytext <- c(paste0(" Simulation started at ", systemtime_start),
                   paste0("Simulation ended at ", systemtime_end),
                   paste0("Number of total polygons:                 ",
                          totalNumberOfFeature),
                   paste0("Number of processed polygons:             ",
                          processNumberOfFeature_line),
                   paste0("Number of successful simulated polygons:  ",
                          success_line))
  
  warningMessage <- errorReport[grep("- W", errorReport)]
  if(length(warningMessage) > 0){
    featureid <- unlist(lapply(warningMessage, function(x){unlist(strsplit(x, "\\("))[2]}))
    featureid <- unlist(lapply(featureid, function(x){unlist(strsplit(x, "\\)"))[1]}))
    featureid <- gsub("Rcrd ID: ", "", featureid)
    featureid <- trimws(featureid)
    layerid <- unlist(lapply(warningMessage, function(x){unlist(strsplit(x, "\\)"))[2]}))
    layerid <- unlist(lapply(layerid, function(x){unlist(strsplit(x, "- W"))[1]}))
    layerid <- trimws(layerid)
    warningMessage <- unlist(lapply(warningMessage, function(x){unlist(strsplit(x, "- W"))[2]}))
    warningMessage <- trimws(warningMessage, which = "left")
    warningTable <- data.table(FEATURE_ID = featureid,
                               LAYER_ID = layerid,
                               MESSAGE = warningMessage)
    rm(warningMessage, featureid, layerid)
    warningTable <- merge(warningTable,
                          polyFile[,.(FEATURE_ID = as.character(FEATURE_ID), MAP_ID, POLYGON_NUMBER)],
                          by = "FEATURE_ID",
                          all.x = TRUE)
    warningTable <- warningTable[,.(FEATURE_ID, MAP_ID, POLYGON_NUMBER, LAYER_ID, MESSAGE)]
  } else {
    warningTable <- data.table(FEATURE_ID = character(),
                               MAP_ID = character(),
                               POLYGON_NUMBER = character(),
                               LAYER_ID = character(),
                               MESSAGE = character())
  }
  errorMessage <- errorReport[grep(" - E ", errorReport) | grep(" - F ", errorReport)]
  errorMessage <- errorReport[grep(" - E ", errorReport)]
  if(length(errorMessage) > 0){
    featureid <- unlist(lapply(errorMessage, function(x){unlist(strsplit(x, "\\("))[2]}))
    featureid <- unlist(lapply(featureid, function(x){unlist(strsplit(x, "\\)"))[1]}))
    featureid <- gsub("Rcrd ID: ", "", featureid)
    featureid <- trimws(featureid)
    layerid <- unlist(lapply(errorMessage, function(x){unlist(strsplit(x, "\\)"))[2]}))
    layerid <- unlist(lapply(layerid, function(x){unlist(strsplit(x, "- E"))[1]}))
    layerid <- trimws(layerid)
    errorMessage <- unlist(lapply(errorMessage, function(x){unlist(strsplit(x, "- E"))[2]}))
    errorMessage <- trimws(errorMessage, which = "left")
    errorTable <- data.table(FEATURE_ID = featureid,
                             LAYER_ID = layerid,
                             MESSAGE = errorMessage)
    rm(errorMessage, featureid, layerid)
    errorTable <- merge(errorTable,
                        polyFile[,.(FEATURE_ID = as.character(FEATURE_ID), MAP_ID, POLYGON_NUMBER)],
                        by = "FEATURE_ID",
                        all.x = TRUE)
    errorTable <- errorTable[,.(FEATURE_ID, MAP_ID, POLYGON_NUMBER, LAYER_ID, MESSAGE)]
  } else {
    errorTable <- data.table(FEATURE_ID = character(),
                             MAP_ID = character(),
                             POLYGON_NUMBER = character(),
                             LAYER_ID = character(),
                             MESSAGE = character())
  }
  errorMessage_f <- errorReport[grep(" - F ", errorReport)]
  if(length(errorMessage_f) > 0){
    featureid <- unlist(lapply(errorMessage_f, function(x){unlist(strsplit(x, "\\("))[2]}))
    featureid <- unlist(lapply(featureid, function(x){unlist(strsplit(x, "\\)"))[1]}))
    featureid <- gsub("Rcrd ID: ", "", featureid)
    featureid <- trimws(featureid)
    layerid <- ""
    errorMessage_f <- unlist(lapply(errorMessage_f, function(x){unlist(strsplit(x, "- F"))[2]}))
    errorMessage_f <- trimws(errorMessage_f, which = "left")
    errorTable_f <- data.table(FEATURE_ID = featureid,
                               LAYER_ID = layerid,
                               MESSAGE = errorMessage_f)
    rm(errorMessage_f, featureid, layerid)
    errorTable_f <- merge(errorTable_f,
                          polyFile[,.(FEATURE_ID = as.character(FEATURE_ID), MAP_ID, POLYGON_NUMBER)],
                          by = "FEATURE_ID",
                          all.x = TRUE)
    errorTable_f <- errorTable_f[,.(FEATURE_ID, MAP_ID, POLYGON_NUMBER, LAYER_ID, MESSAGE)]
  } else {
    errorTable_f <- data.table(FEATURE_ID = character(),
                               MAP_ID = character(),
                               POLYGON_NUMBER = character(),
                               LAYER_ID = character(),
                               MESSAGE = character())
  }
  errorTable <- rbind(errorTable, errorTable_f)
  return(list("summary" = summarytext,
              "yieldTable" = data.table(yieldTable),
              "warningTable" = warningTable,
              "errorTable" = errorTable,
              "errorReport" = errorReport,
              "logReport" = logReport,
              "vdyp7Log" = vdyp7log,
              "metadata" = list("method" = "nonParallel",
                                "numberOfChunks" = numberOfChunks,
                                "polyFile" = polyFile,
                                "layerFile" = layerFile,
                                "tempDir" = temppath)))
}

# Projects the sorted polygons in chunks of at most chunkSize polygons, one
# chunk after another, because the backend accepts a limited number of polygons
# in one request. A chunk holds the layer rows of its polygons; a chunk with no
# polygon or layer rows is skipped, so an empty input is never sent. Stops at
# the first chunk that fails. Returns the results of all chunks combined.
projectInChunks <- function(polyFile, polyIds, layerFile, layerIds, chunkSize,
                            baseRequest, json, requestTimeout, temppath,
                            yieldtableformat, projVolume, projBiomass, logFile){
  numberOfPolygons <- nrow(polyFile)
  chunkStarts <- seq(1, numberOfPolygons, by = chunkSize)
  numberOfChunks <- length(chunkStarts)
  yieldTables <- list()
  tableNumOffset <- 0L
  errorReport <- character()
  logReport <- character()
  vdyp7log <- NULL
  processNumberOfFeature <- 0
  completedPolygons <- 0

  for(chunkIndex in seq_len(numberOfChunks)){
    chunkRows <- chunkStarts[chunkIndex]:min(chunkStarts[chunkIndex] + chunkSize - 1, numberOfPolygons)
    chunkPoly <- polyFile[chunkRows]
    chunkLayer <- layerFile[which(layerIds %in% polyIds[chunkRows])]
    if(nrow(chunkPoly) == 0 || nrow(chunkLayer) == 0){
      next
    }

    chunkPath <- file.path(temppath, paste0("chunk", chunkIndex))
    outcome <- sendChunk(chunkPoly, chunkLayer, chunkPath, baseRequest, json, requestTimeout)
    if(!inherits(outcome, "httr2_response")){
      stop(sprintf(paste0("VDYP8 request for chunk %d of %d (FEATURE_ID %s to %s) failed after %d attempt(s): %s. ",
                          "%d of %d polygons completed before the failure."),
                   chunkIndex, numberOfChunks,
                   as.character(chunkPoly$FEATURE_ID[1]),
                   as.character(chunkPoly$FEATURE_ID[nrow(chunkPoly)]),
                   outcome$attempts, outcome$problem,
                   completedPolygons, numberOfPolygons),
           call. = FALSE)
    }

    chunkResults <- readChunkResults(outcome, chunkPath, yieldtableformat,
                                     projVolume, projBiomass, logFile)
    yieldTable <- chunkResults$yieldTable
    if(!is.null(yieldTable)){
      # Each response numbers its tables from 1; continue the numbering in chunk order.
      if("TABLE_NUM" %in% names(yieldTable) && nrow(yieldTable) > 0){
        yieldTable$TABLE_NUM <- yieldTable$TABLE_NUM + tableNumOffset
        tableNumOffset <- max(yieldTable$TABLE_NUM)
      }
      yieldTables[[length(yieldTables) + 1]] <- yieldTable
    }
    errorReport <- c(errorReport, chunkResults$errorReport)
    logReport <- c(logReport, chunkResults$logReport)
    vdyp7log <- c(vdyp7log, chunkResults$vdyp7log)
    processNumberOfFeature <- processNumberOfFeature + chunkResults$processNumberOfFeature
    completedPolygons <- completedPolygons + nrow(chunkPoly)
  }

  list(yieldTable = data.table::rbindlist(yieldTables, use.names = TRUE, fill = TRUE),
       errorReport = errorReport,
       logReport = logReport,
       vdyp7log = vdyp7log,
       processNumberOfFeature = processNumberOfFeature,
       numberOfChunks = numberOfChunks)
}

# Writes the polygon and layer rows of one chunk to chunkPath and sends them,
# with the projection parameters, to VDYP8. Returns the outcome of
# performChunkRequest.
sendChunk <- function(chunkPoly, chunkLayer, chunkPath, baseRequest, json, requestTimeout){
  dir.create(chunkPath)
  polyFileLocation <- file.path(chunkPath, "polyfile.csv")
  layerFileLocation <- file.path(chunkPath, "layerfile.csv")
  write.table(chunkPoly,
              file = polyFileLocation,
              row.names = FALSE, sep = ",", na = "")
  write.table(chunkLayer,
              file = layerFileLocation,
              row.names = FALSE, sep = ",", na = "")

  chunkRequest <- baseRequest |>
    httr2::req_body_multipart(
      # JSON part
      `Projection Parameters` = curl::form_data(
        json,
        type = "application/json"
      ),
      # Two CSV files
      `HCSV-Polygon` = curl::form_file(polyFileLocation, type = "text/csv"),
      `HCSV-Layers`  = curl::form_file(layerFileLocation,  type = "text/csv")
    )
  performChunkRequest(chunkRequest, requestTimeout)
}

# Unzips the response of one chunk into chunkPath and reads its yield table,
# error log, progress log and, when logFile is TRUE, debug log. yieldTable is
# NULL when the response holds no yield table, which happens when none of the
# chunk's polygons succeeded.
readChunkResults <- function(resp, chunkPath, yieldtableformat,
                             projVolume, projBiomass, logFile){
  zip_path <- file.path(chunkPath, "vdyp8results.zip")
  writeBin(httr2::resp_body_raw(resp), zip_path)
  unzip(zip_path, exdir = chunkPath)

  yieldTable <- NULL
  yield_path <- file.path(chunkPath, paste0("YieldTable.", yieldtableformat))
  if(file.exists(yield_path)){
    yieldTable <- read.table(yield_path,
                             sep = ",", header = TRUE,
                             stringsAsFactors = FALSE)

    #TODO this is problematic... We may have to implement a different output type to support it. IF we were to implement the Biomass AND Volume instead that may be perferable
    if(projBiomass | logFile){
      yieldTable_all <- extractBYTable(rawYieldTable = yieldTable,
                                       volIncluded = projVolume,
                                       biomIncluded = projBiomass)
      yieldTable <- yieldTable_all$yieldTable
    }
  }

  errorReport <- readLines(file.path(chunkPath, "ErrorLog.txt"),
                           warn = FALSE)
  logReport <- readLines(file.path(chunkPath, "ProgressLog.txt"),
                         warn = FALSE)
  if (logFile){
    vdyp7log <- readLines(file.path(chunkPath, "DebugLog.txt"),
                          warn = FALSE)
  } else {
    vdyp7log <- NULL
  }
  processNumberOfFeature <- processedPolygonCount(logReport)

  list(yieldTable = yieldTable,
       errorReport = errorReport,
       logReport = logReport,
       vdyp7log = vdyp7log,
       processNumberOfFeature = processNumberOfFeature)
}

# Returns the number of processed polygons in one progress log. The backend
# writes "Processing summary: 254 polygons processed + 46 skipped = 300 seen";
# older backends wrote "Polygons Processed: 300". Returns NA when the log has
# neither line.
processedPolygonCount <- function(logReport){
  summaryLine <- grep("^Processing summary: [0-9]+ polygons processed", logReport, value = TRUE)
  if(length(summaryLine) > 0){
    return(as.numeric(sub("^Processing summary: ([0-9]+) polygons processed.*", "\\1",
                           summaryLine[length(summaryLine)])))
  }
  oldLine <- grep("Polygons Processed:", logReport, value = TRUE)
  if(length(oldLine) > 0){
    return(as.numeric(unlist(strsplit(oldLine[1], ":"))[2]))
  }
  NA_real_
}

# Returns FEATURE_ID as numbers. Stops, naming the values, when any of them is
# not a number.
featureIdAsNumber <- function(ids, fileName){
  values <- suppressWarnings(as.numeric(as.character(ids)))
  notNumbers <- unique(as.character(ids)[is.na(values)])
  if(length(notNumbers) > 0){
    stop(fileName, " has FEATURE_ID values that are not numbers: ",
         paste(notNumbers, collapse = ", "), call. = FALSE)
  }
  values
}

# Performs the request of one chunk. A timeout or status 429, 502,
# 503 or 504 is retried, with waits of requestTimeout and then twice that, up
# to maxAttempts attempts in total. Returns the response, or a list with the
# number of attempts and the problem when the request did not succeed.
performChunkRequest <- function(req, requestTimeout, maxAttempts = 3){
  retryStatus <- c(429L, 502L, 503L, 504L)
  for(attempt in seq_len(maxAttempts)){
    outcome <- tryCatch(httr2::req_perform(req),
                        httr2_failure = function(e) e)
    if(inherits(outcome, "httr2_response")){
      status <- httr2::resp_status(outcome)
      if(status < 400){
        return(outcome)
      }
      problem <- paste("HTTP", status, httr2::resp_status_desc(outcome))
      body <- tryCatch(httr2::resp_body_string(outcome), error = function(e) "")
      if(nzchar(body)){
        problem <- paste0(problem, ": ", substr(body, 1, 500))
      }
      retryable <- status %in% retryStatus
    } else {
      retryable <- inherits(outcome$parent, "curl_error_operation_timedout")
      problem <- if(retryable) "the request timed out" else conditionMessage(outcome)
      if(!is.null(outcome$parent)){
        problem <- paste0(problem, " (", conditionMessage(outcome$parent), ")")
      }
    }
    if(!retryable || attempt == maxAttempts){
      return(list(attempts = attempt, problem = problem))
    }
    backoffWait(requestTimeout * 2^(attempt - 1))
  }
}

# Waits between attempts of a chunk request (VDYP-1515). Tests replace it with
# testthat::local_mocked_bindings().
backoffWait <- function(seconds){
  Sys.sleep(seconds)
}
