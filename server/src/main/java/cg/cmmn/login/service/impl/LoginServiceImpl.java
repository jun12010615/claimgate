package cg.cmmn.login.service.impl;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import javax.annotation.Resource;

import org.egovframe.rte.fdl.cmmn.EgovAbstractServiceImpl;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import cg.cmmn.login.service.LoginResult;
import cg.cmmn.login.service.LoginService;
import cg.cmmn.session.SessionUser;

/**
 * <pre>
 * @title   로그인
 * @desc    LoginServiceImpl
 * </pre>
 *
 * 보안 처리
 * <ul>
 *   <li>BCrypt 비교, 실패 메시지 통일 (사번 존재 여부 노출 금지)</li>
 *   <li>없는 사번이어도 BCrypt 비교를 한 번 수행 → 응답 시간으로 사번 존재 여부를 알 수 없게</li>
 *   <li>{@value LoginService#MAX_FAIL_CNT}회 실패 시 잠금</li>
 * </ul>
 */
@Service("loginService")
public class LoginServiceImpl extends EgovAbstractServiceImpl implements LoginService {

	/** 존재하지 않는 사번일 때 응답 시간을 맞추기 위한 임의의 BCrypt 해시 (같은 cost=10) */
	private static final String DUMMY_HASH = "$2a$10$qfNJtNSLP90RgO.7mnEpUONgcoI8YSnKURE.HoEBXTGVPj9wJCkmG";

	@Resource(name = "loginDAO")
	private LoginDAO loginDAO;

	@Resource(name = "passwordEncoder")
	private PasswordEncoder passwordEncoder;

	@Override
	public LoginResult updateLogin(String userNo, String password) {
		if (isBlank(userNo) || isBlank(password)) {
			return LoginResult.fail();
		}

		Map<String, Object> user = loginDAO.selectUser(userNo);
		if (user == null) {
			passwordEncoder.matches(password, DUMMY_HASH);
			return LoginResult.fail();
		}

		if (toInt(user.get("LOGIN_FAIL_CNT")) >= MAX_FAIL_CNT) {
			return LoginResult.locked();
		}

		if (!passwordEncoder.matches(password, (String) user.get("PASSWORD_HASH"))) {
			loginDAO.updateLoginFail(userNo);
			return LoginResult.fail();
		}

		loginDAO.updateLoginSuccess(userNo);
		return LoginResult.success(new SessionUser(
				  (String) user.get("USER_NO")
				, (String) user.get("USER_NM")
				, (String) user.get("GWONHAN_CD")
				, (String) user.get("TEAM_CD")));
	}

	@Override
	public List<Map<String, Object>> selectMenu(String gwonhanCd) {
		return loginDAO.selectMenu(gwonhanCd);
	}

	@Override
	public boolean hasPgmAuth(String pgmId, String gwonhanCd) {
		return loginDAO.selectPgmAuthCnt(pgmId, gwonhanCd) > 0;
	}

	private static boolean isBlank(String s) {
		return s == null || s.isBlank();
	}

	private static int toInt(Object o) {
		if (o instanceof Number) {
			return ((Number) o).intValue();
		}
		return o == null ? 0 : new BigDecimal(String.valueOf(o)).intValue();
	}
}
