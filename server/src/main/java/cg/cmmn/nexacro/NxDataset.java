package cg.cmmn.nexacro;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * <pre>
 * @title   넥사크로 Dataset (서버 측 표현)
 * @desc    X-API의 DataSet 대신 쓰는 최소 구현.
 *          서비스 계층에는 이 클래스를 넘기지 않고 {@link #toRowMaps()} 결과(List&lt;Map&gt;)만 넘긴다.
 *          → 서비스가 넥사크로에 의존하지 않음 (REST 등 다른 어댑터로 교체 가능)
 * </pre>
 */
public class NxDataset {

	/** 행 상태 키 (I/U/D/N) */
	public static final String ROWTYPE_KEY = "_ROWTYPE";
	/** UPDATE 행의 원본값 Map 키 */
	public static final String ORG_KEY     = "_ORG";

	private final String id;
	private final List<NxColumn> columns = new ArrayList<>();
	private final List<Row> rows = new ArrayList<>();

	public NxDataset(String id) {
		this.id = id;
	}

	public String getId() {
		return id;
	}

	public List<NxColumn> getColumns() {
		return Collections.unmodifiableList(columns);
	}

	public List<Row> getRows() {
		return Collections.unmodifiableList(rows);
	}

	public void addColumn(NxColumn column) {
		columns.add(column);
	}

	public NxColumn getColumn(String columnId) {
		for (NxColumn c : columns) {
			if (c.id().equals(columnId)) {
				return c;
			}
		}
		return null;
	}

	public Row addRow(NxRowType type) {
		Row row = new Row(type);
		rows.add(row);
		return row;
	}

	/**
	 * 행 목록을 Map 목록으로 변환.
	 * 각 Map에는 컬럼값 + {@value #ROWTYPE_KEY}(I/U/D/N) + UPDATE 행이면 {@value #ORG_KEY}(원본값 Map)이 들어간다.
	 * ConstColumn 값도 각 행에 채워 준다.
	 */
	public List<Map<String, Object>> toRowMaps() {
		List<Map<String, Object>> list = new ArrayList<>(rows.size());
		for (Row row : rows) {
			Map<String, Object> map = new LinkedHashMap<>();
			for (NxColumn c : columns) {
				map.put(c.id(), c.isConst() ? c.constValue() : row.values.get(c.id()));
			}
			map.put(ROWTYPE_KEY, row.type.getCode());
			if (!row.orgValues.isEmpty()) {
				map.put(ORG_KEY, new LinkedHashMap<>(row.orgValues));
			}
			list.add(map);
		}
		return list;
	}

	/** Dataset 한 행 */
	public static class Row {

		private final NxRowType type;
		private final Map<String, Object> values = new LinkedHashMap<>();
		private final Map<String, Object> orgValues = new LinkedHashMap<>();

		Row(NxRowType type) {
			this.type = type;
		}

		public NxRowType getType() {
			return type;
		}

		public Object get(String columnId) {
			return values.get(columnId);
		}

		public Object getOrg(String columnId) {
			return orgValues.get(columnId);
		}

		public Row set(String columnId, Object value) {
			values.put(columnId, value);
			return this;
		}

		public Row setOrg(String columnId, Object value) {
			orgValues.put(columnId, value);
			return this;
		}

		public boolean hasOrg() {
			return !orgValues.isEmpty();
		}
	}
}
