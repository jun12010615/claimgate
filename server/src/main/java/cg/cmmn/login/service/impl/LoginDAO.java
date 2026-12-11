package cg.cmmn.login.service.impl;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.egovframe.rte.psl.dataaccess.EgovAbstractMapper;
import org.springframework.stereotype.Repository;

/**
 * <pre>
 * @title   로그인·메뉴 DAO
 * @desc    eGov 규칙: EgovAbstractMapper 상속, statement ID 문자열로 호출 (Mapper 인터페이스 없음)
 * </pre>
 */
@Repository("loginDAO")
public class LoginDAO extends EgovAbstractMapper {

	public Map<String, Object> selectUser(String userNo) {
		return selectOne("LoginMapper.selectUser", param("USER_NO", userNo));
	}

	/** 세션 유효성 확인용 (사용 여부·잠금·버전만) */
	public Map<String, Object> selectUserState(String userNo) {
		return selectOne("LoginMapper.selectUserState", param("USER_NO", userNo));
	}

	public int updateLoginSuccess(String userNo) {
		return update("LoginMapper.updateLoginSuccess", param("USER_NO", userNo));
	}

	public int updateLoginFail(String userNo) {
		return update("LoginMapper.updateLoginFail", param("USER_NO", userNo));
	}

	public int updatePassword(String userNo, String passwordHash) {
		Map<String, Object> p = param("USER_NO", userNo);
		p.put("PASSWORD_HASH", passwordHash);
		return update("LoginMapper.updatePassword", p);
	}

	public List<Map<String, Object>> selectMenu(String gwonhanCd) {
		return selectList("LoginMapper.selectMenu", param("GWONHAN_CD", gwonhanCd));
	}

	public int selectPgmAuthCnt(String pgmId, String gwonhanCd) {
		Map<String, Object> p = param("PGM_ID", pgmId);
		p.put("GWONHAN_CD", gwonhanCd);
		Integer cnt = selectOne("LoginMapper.selectPgmAuthCnt", p);
		return cnt == null ? 0 : cnt;
	}

	private static Map<String, Object> param(String key, Object value) {
		Map<String, Object> m = new HashMap<>();
		m.put(key, value);
		return m;
	}
}
