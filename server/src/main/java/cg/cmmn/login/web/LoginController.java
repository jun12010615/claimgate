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
 */
@Controller
public class LoginController {

	@Resource(name = "loginService")
	private LoginService loginService;

	/*
	 * 로그인 : 성공 시 세션 재발급 + 사용자정보(dsUserInfo) + 메뉴(dsMenu)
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
			SessionUtil.login(request, user);

			List<Map<String, Object>> menu = loginService.selectMenu(user.gwonhanCd());
			nxRes.setDataSet(List.of(user.toMap()), "dsUserInfo");
			nxRes.setDataSet(menu, "dsMenu");
			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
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
