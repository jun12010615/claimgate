package cg.cmmn.nexacro;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 넥사크로 요청/응답 한 건 = Parameters(변수) + Dataset 여러 개.
 */
public class NxPlatformData {

	private final Map<String, String> variables = new LinkedHashMap<>();
	private final Map<String, NxDataset> datasets = new LinkedHashMap<>();

	public Map<String, String> getVariables() {
		return Collections.unmodifiableMap(variables);
	}

	public String getVariable(String id) {
		return variables.get(id);
	}

	public NxPlatformData setVariable(String id, String value) {
		variables.put(id, value);
		return this;
	}

	public Map<String, NxDataset> getDatasets() {
		return Collections.unmodifiableMap(datasets);
	}

	public NxDataset getDataset(String id) {
		return datasets.get(id);
	}

	public NxPlatformData addDataset(NxDataset ds) {
		datasets.put(ds.getId(), ds);
		return this;
	}
}
