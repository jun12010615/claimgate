package cg.cmmn.nexacro;

/**
 * Dataset 컬럼 정의 (ColumnInfo/Column, ConstColumn).
 *
 * @param id         컬럼 ID
 * @param type       STRING / INT / BIGDECIMAL / FLOAT / DATE / DATETIME / TIME / BLOB
 * @param size       크기 (문자열 길이)
 * @param constValue ConstColumn이면 모든 행에 공통인 값, 일반 컬럼이면 null
 */
public record NxColumn(String id, String type, int size, String constValue) {

	public NxColumn(String id, String type, int size) {
		this(id, type, size, null);
	}

	public boolean isConst() {
		return constValue != null;
	}

	public boolean isNumeric() {
		return "INT".equals(type) || "BIGDECIMAL".equals(type) || "FLOAT".equals(type) || "DECIMAL".equals(type);
	}
}
