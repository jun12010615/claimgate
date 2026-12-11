package cg.ins.cmmn.uisim;

/**
 * 의심 등급 (공통코드 SG030).
 *
 * <pre>
 *   L 정상    0 ~ 39   일반 처리
 *   M 주의   40 ~ 69   화면 경고
 *   H 고위험 70 ~      결재 승인 시 확인 사유 필수 (서버 강제)
 * </pre>
 */
public enum UisimGrade {

	L("L", "정상"),
	M("M", "주의"),
	H("H", "고위험");

	public static final int M_FROM = 40;
	public static final int H_FROM = 70;

	private final String code;
	private final String nm;

	UisimGrade(String code, String nm) {
		this.code = code;
		this.nm = nm;
	}

	public String getCode() {
		return code;
	}

	public String getNm() {
		return nm;
	}

	public static UisimGrade of(int jeomsu) {
		if (jeomsu >= H_FROM) {
			return H;
		}
		return jeomsu >= M_FROM ? M : L;
	}
}
