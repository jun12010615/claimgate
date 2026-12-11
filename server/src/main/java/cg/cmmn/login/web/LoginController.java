package cg.cmmn.login.web;

import java.util.List;
import java.util.Map;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;

import cg.cmmn.exception.BizException;
import cg.cmmn.login.service.LoginResult;
import cg.cmmn.login.service.LoginService;
import cg.cmmn.login.service.PasswordChangeResult;
import cg.cmmn.login.service.PasswordPolicy;
import cg.cmmn.nexacro.NxRequest;
import cg.cmmn.nexacro.NxResponse;
import cg.cmmn.session.SessionUser;
import cg.cmmn.session.SessionUtil;

/**
 * <pre>
 * @title   로그인 / 로그아웃
 * @desc    LoginController
 * @package cg.cmmn.login.web
 * </pre>
 *
 * @since   2026. 12. 11.
 * @version 1.0
 * =================== 변경 내역 ==================
 * 날짜              변경자      내용
 * ------------------------------------------------
 * 2026. 12. 11.     강준일      최초작성
 * 2026. 12. 12.     강준일      임시 비밀번호 변경 강제(PW_CHG_REQ_YN), 본인 비밀번호 변경
 */
@Controller
public class LoginController {

	@Resource(name = "loginService")
	private LoginService loginService;

	/*
	 * 로그인 : 성공 시 세션 재발급 + 사용자정보(dsUserInfo) + 메뉴(dsMenu)
	 *          임시 비밀번호면 dsUserInfo.PW_CHG_REQ_YN = 'Y' → 화면이 변경 팝업을 강제로 띄움
	 *          (화면은 편의일 뿐, 실제 차단은 AuthInterceptor가 서버에서 함)
	 */
	@RequestMapping(value = "/login/login.do", method = RequestMethod.POST)
	public void login(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receivePlatformData(request);

			LoginResult result = loginService.updateLogin(nxReq.getString("USER_NO"), nxReq.getString("PASSWORD"));
			if (result.status() == LoginResult.Status.LOCKED) {
				throw new BizException("비밀번호를 " + LoginService.MAX_FAIL_CNT + "회 이상 틀려 계정이 잠겼습니다. 관리자에게 문의하세요.");
			}
			if (!result.isSuccess()) {
				throw new BizException("사번 또는 비밀번호가 올바르지 않습니다.");
			}

			SessionUser user = result.user();
			SessionUtil.login(request, user, result.versionNo(), result.pwChgReq());

			Map<String, Object> userInfo = user.toMap();
			userInfo.put("PW_CHG_REQ_YN", result.pwChgReq() ? "Y" : "N");

			List<Map<String, Object>> menu = loginService.selectMenu(user.gwonhanCd());
			nxRes.setDataSet(List.of(userInfo), "dsUserInfo");
			nxRes.setDataSet(menu, "dsMenu");
			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}

	/*
	 * 본인 비밀번호 변경 (현재 비밀번호 확인 필수)
	 *   현재 비밀번호를 5회 틀리면 계정이 잠기고 세션도 끊는다 (로그인된 화면에서 무한 대입 방지)
	 */
	@RequestMapping(value = "/login/changePassword.do", method = RequestMethod.POST)
	public void changePassword(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receivePlatformData(request);
			SessionUser user = nxReq.getUser();

			PasswordChangeResult result = loginService.updatePassword(
					user.userNo(), nxReq.getString("CUR_PASSWORD"), nxReq.getString("NEW_PASSWORD"));

			switch (result.status()) {
				case LOCKED:
					SessionUtil.logout(request);
					throw new BizException("비밀번호를 " + LoginService.MAX_FAIL_CNT + "회 이상 틀려 계정이 잠겼습니다. 관리자에게 문의하세요.");
				case WRONG_CURRENT:
					throw new BizException("현재 비밀번호가 올바르지 않습니다.");
				default:
					SessionUtil.passwordChanged(request, result.newVersionNo());
			}
			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}

	/*
	 * 비밀번호 정책 안내문 (팝업이 서버와 같은 문장을 보여 주도록)
	 */
	@RequestMapping(value = "/login/selectPasswordPolicy.do", method = RequestMethod.POST)
	public void selectPasswordPolicy(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxResponse nxRes = new NxResponse();
		nxRes.setVariable("POLICY_GUIDE", PasswordPolicy.GUIDE);
		nxRes.sendPlatformData(response);
	}

	/*
	 * 로그아웃
	 */
	@RequestMapping(value = "/login/logout.do", method = RequestMethod.POST)
	public void logout(HttpServletRequest request, HttpServletResponse response) throws Exception {
		SessionUtil.logout(request);
		new NxResponse().sendPlatformData(response);
	}
}
