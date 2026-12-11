package cg.cmmn.session;

import java.io.Serializable;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 로그인 사용자 (세션 저장).
 * 매퍼에서는 {@code #{session.USER_NO}} 형태로 쓰도록 {@link #toMap()}으로 변환해 넘긴다.
 *
 * @param userNo    사번
 * @param userNm    이름
 * @param gwonhanCd 권한 (CM010: 01 접수담당, 02 손해사정사, 03 심사팀장, 09 관리자)
 * @param teamCd    소속 팀
 */
public record SessionUser(String userNo, String userNm, String gwonhanCd, String teamCd) implements Serializable {

	public static final String GWONHAN_JEOPSU    = "01";
	public static final String GWONHAN_SAJEONGSA = "02";
	public static final String GWONHAN_TEAMJANG  = "03";
	public static final String GWONHAN_ADMIN     = "09";

	public boolean hasGwonhan(String... codes) {
		for (String c : codes) {
			if (c.equals(gwonhanCd)) {
				return true;
			}
		}
		return false;
	}

	public Map<String, Object> toMap() {
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("USER_NO", userNo);
		m.put("USER_NM", userNm);
		m.put("GWONHAN_CD", gwonhanCd);
		m.put("TEAM_CD", teamCd);
		return m;
	}
}
