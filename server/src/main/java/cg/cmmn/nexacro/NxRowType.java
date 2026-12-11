package cg.cmmn.nexacro;

/**
 * <pre>
 * @title   넥사크로 Dataset 행 상태
 * @desc    XML의 Row type 속성 ↔ 서버에서 쓰는 1글자 코드(_ROWTYPE)
 * </pre>
 *
 * <pre>
 *   XML                    코드   의미
 *   (type 속성 없음)        N     변경 없음 (normal)
 *   type="insert"          I     행추가
 *   type="update"          U     수정 (OrgRow에 원본값)
 *   type="delete"          D     삭제
 * </pre>
 */
public enum NxRowType {

	NORMAL(null, "N"),
	INSERT("insert", "I"),
	UPDATE("update", "U"),
	DELETE("delete", "D");

	private final String xmlValue;
	private final String code;

	NxRowType(String xmlValue, String code) {
		this.xmlValue = xmlValue;
		this.code = code;
	}

	public String getXmlValue() {
		return xmlValue;
	}

	public String getCode() {
		return code;
	}

	/** XML type 속성값 → 행 상태. 모르는 값은 예외 (조용히 NORMAL로 처리하면 저장이 누락됨) */
	public static NxRowType fromXml(String value) {
		if (value == null || value.isEmpty() || "normal".equalsIgnoreCase(value)) {
			return NORMAL;
		}
		for (NxRowType t : values()) {
			if (value.equalsIgnoreCase(t.xmlValue)) {
				return t;
			}
		}
		throw new NxProtocolException("알 수 없는 Row type: " + value);
	}
}
