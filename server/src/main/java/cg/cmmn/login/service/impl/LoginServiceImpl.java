package cg.cmmn.login.service.impl;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import javax.annotation.Resource;

import org.egovframe.rte.fdl.cmmn.EgovAbstractServiceImpl;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import cg.cmmn.exception.BizException;
import cg.cmmn.login.service.LoginResult;
import cg.cmmn.login.service.LoginService;
import cg.cmmn.login.service.PasswordChangeResult;
import cg.cmmn.login.service.PasswordPolicy;
import cg.cmmn.session.SessionUser;

/**
 * <pre>
 * @title   로그인 / 본인 비밀번호 변경
 * @desc    LoginServiceImpl
 * </pre>
 *
 * 보안 처리
 * <ul>
 *   <li>BCrypt 비교, 실패 메시지 통일 (사번 존재 여부 노출 금지)</li>
 *   <li>없는 사번이어도 BCrypt 비교를 한 번 수행 → 응답 시간으로 사번 존재 여부를 알 수 없게</li>
 *   <li>{@value LoginService#MAX_FAIL_CNT}회 실패 시 잠금 (로그인·비밀번호 변경의 현재 비밀번호 확인 모두 같은 횟수에 누적)</li>
 * </ul>
 *
 * @since   2026. 12. 11.
 * =================== 변경 내역 ==================
 * 날짜              변경자      내용
 * ------------------------------------------------
 * 2026. 12. 11.     강준일      최초작성
 * 2026. 12. 12.     강준일      비밀번호 변경, 임시 비밀번호 변경 강제, 세션 유효성 확인 추가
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

		if (toLong(user.get("LOGIN_FAIL_CNT")) >= MAX_FAIL_CNT) {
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
				, (String) user.get("TEAM_CD"))
				, "Y".equals(user.get("PW_CHG_REQ_YN"))
				, toLong(user.get("VERSION_NO")));
	}

	/**
	 * 처리 순서: 입력 확인 → 잠금 확인 → 현재 비밀번호 확인(틀리면 횟수 +1 후 결과 반환)
	 *           → 정책 검사 → 현재와 같은 비밀번호 금지 → 변경
	 */
	@Override
	public PasswordChangeResult updatePassword(String userNo, String curPassword, String newPassword) {
		if (isBlank(curPassword)) {
			throw new BizException("현재 비밀번호 은(는) 필수입력항목입니다.");
		}
		if (isBlank(newPassword)) {
			throw new BizException("새 비밀번호 은(는) 필수입력항목입니다.");
		}

		Map<String, Object> user = loginDAO.selectUser(userNo);
		if (user == null) {
			throw new BizException("사용할 수 없는 계정입니다. 관리자에게 문의하세요.");
		}
		if (toLong(user.get("LOGIN_FAIL_CNT")) >= MAX_FAIL_CNT) {
			return PasswordChangeResult.locked();
		}

		String hash = (String) user.get("PASSWORD_HASH");
		if (!passwordEncoder.matches(curPassword, hash)) {
			loginDAO.updateLoginFail(userNo);
			return (toLong(user.get("LOGIN_FAIL_CNT")) + 1 >= MAX_FAIL_CNT)
					? PasswordChangeResult.locked()
					: PasswordChangeResult.wrongCurrent();
		}

		PasswordPolicy.validate(userNo, newPassword);
		if (passwordEncoder.matches(newPassword, hash)) {
			throw new BizException("새 비밀번호가 현재 비밀번호와 같습니다. 다른 비밀번호를 입력하세요.");
		}

		if (loginDAO.updatePassword(userNo, passwordEncoder.encode(newPassword)) != 1) {
			throw new BizException("비밀번호를 변경하지 못했습니다. 다시 로그인한 후 처리하세요.");
		}
		return PasswordChangeResult.success(toLong(loginDAO.selectUser(userNo).get("VERSION_NO")));
	}

	@Override
	public List<Map<String, Object>> selectMenu(String gwonhanCd) {
		return loginDAO.selectMenu(gwonhanCd);
	}

	@Override
	public boolean hasPgmAuth(String pgmId, String gwonhanCd) {
		return loginDAO.selectPgmAuthCnt(pgmId, gwonhanCd) > 0;
	}

	@Override
	public boolean isSessionValid(String userNo, long sessionVersionNo) {
		Map<String, Object> state = loginDAO.selectUserState(userNo);
		return state != null
				&& "Y".equals(state.get("SAYONG_YN"))
				&& toLong(state.get("LOGIN_FAIL_CNT")) < MAX_FAIL_CNT
				&& toLong(state.get("VERSION_NO")) == sessionVersionNo;
	}

	private static boolean isBlank(String s) {
		return s == null || s.isBlank();
	}

	private static long toLong(Object o) {
		if (o instanceof Number) {
			return ((Number) o).longValue();
		}
		return o == null ? 0 : new BigDecimal(String.valueOf(o)).longValue();
	}
}
