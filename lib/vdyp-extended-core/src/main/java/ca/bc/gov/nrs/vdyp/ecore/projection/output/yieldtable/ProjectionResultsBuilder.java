package ca.bc.gov.nrs.vdyp.ecore.projection.output.yieldtable;

import java.util.HashMap;
import java.util.Map;

import ca.bc.gov.nrs.vdyp.ecore.api.v1.exceptions.YieldTableGenerationException;
import ca.bc.gov.nrs.vdyp.ecore.projection.PolygonProjectionState;
import ca.bc.gov.nrs.vdyp.ecore.projection.ProjectionStageCode;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.Polygon;
import ca.bc.gov.nrs.vdyp.ecore.projection.model.enumerations.ProjectionTypeCode;
import ca.bc.gov.nrs.vdyp.model.VdypPolygon;

public class ProjectionResultsBuilder {

	public static Map<Integer, VdypPolygon> read(
			Polygon polygon, PolygonProjectionState state, ProjectionTypeCode projectionType,
			ProjectionResultsReader forwardReader, ProjectionResultsReader backwardsReader
	) throws YieldTableGenerationException {

		var resultsByYear = new HashMap<Integer, VdypPolygon>();

		var forwardResultsByYear = readComponentResults(
				polygon, projectionType, ProjectionStageCode.Forward, forwardReader, state
		);
		resultsByYear.putAll(forwardResultsByYear);

		// FORWARD starts from the polygon produced by the initial processing (FIPSTART/VRISTART), so the first year it
		// reports is the first year yields are valid (VDYP7: iFirstYearValidYields, set by initial processing).
		forwardResultsByYear.keySet().stream().min(Integer::compare).ifPresent(
				firstYear -> state.setFirstYearValidYields(ProjectionStageCode.Initial, projectionType, firstYear)
		);

		var backResultsByYear = readComponentResults(
				polygon, projectionType, ProjectionStageCode.Back, backwardsReader, state
		);

		// BACK regresses from the reference year and so also reports it, as does FORWARD. FORWARD results take
		// precedence for any year reported by both.
		backResultsByYear.forEach(resultsByYear::putIfAbsent);

		return resultsByYear;
	}

	private static Map<Integer, VdypPolygon> readComponentResults(
			Polygon polygon, ProjectionTypeCode projectionType, ProjectionStageCode stageCode,
			ProjectionResultsReader reader, PolygonProjectionState state
	) throws YieldTableGenerationException {

		if (state.didRunProjectionStage(stageCode, projectionType)) {
			return reader.read(polygon);
		} else {
			return new HashMap<>();
		}
	}
}
