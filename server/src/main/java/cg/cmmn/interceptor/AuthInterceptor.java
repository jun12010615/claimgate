package cg.cmmn.interceptor;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.servlet.HandlerInterceptor;

import cg.cmmn.log.AccessLogContext;
import cg.cmmn.login.service.LoginService;
import cg.cmmn.nexacro.NxErrorCode;
import cg.cmmn.nexacro.NxResponse;
import cg.cmmn.session.SessionUser;
import cg.cmmn.session.SessionUtil;

/**
 * <pre>
 * @title   세션·화면 권한 인터셉터
 * @desc    1) 세션 없음 → ErrorCode -9009 (클라이언트가 로그인 화면으로 이동)
 *          2) 로그인 이후 계정이 바뀜 (사용중지·잠금·관리자 변경·비밀번호 초기화) → 세션을 끊고 -9009
 *          3) 임시 비밀번호로 로그인한 상태 → 비밀번호 변경 외의 모든 요청 차단
 *          4) URL이 /{화면ID}/xxx.do 이면, 그 화면에 대한 메뉴 권한이 있는지 확인
 * </pre>
 *
 * 왜 URL로 권한을 확인하나
 * <ul>
 *   <li>규칙상 화면 ID가 URL에 들어간다 (/sg01_001_t/saveMain.do)</li>
 *   <li>메뉴에서 화면을 숨기는 것만으로는 부족하다 → 메뉴가 없는 사용자가 URL을 직접 호출해도 서버에서 막아야 함</li>
 *   <li>화면마다 권한 코드를 반복하지 않고 한 곳에서 처리</li>
 * </ul>
 *
 * 왜 요청마다 DB에서 계정 상태를 확인하나 (2)
 * <ul>
 *   <li>세션에는 로그인 시점의 권한이 들어 있다 → 관리자가 권한을 내리거나 사용중지해도 세션이 살아 있으면 계속 쓸 수 있음</li>
 *   <li>CM_USER_M.VERSION_NO를 로그인 시 세션에 넣어 두고, 다르면 끊는다 (PK 조회 1건이라 비용이 작다)</li>
 * </ul>
 */
public class AuthInterceptor implements HandlerInterceptor {

	private static final Logger LOGGER = LoggerFactory.getLogger(AuthInterceptor.class);

	/** /sg01_001_t/xxx.do → sg01_001_t */
	private static final Pattern PGM_URL = Pattern.compile("^/([a-z]{2}\\d{2}_\\d{3}_t)/[A-Za-z]+\\.do$");

	/** 임시 비밀번호 상태에서도 허용하는 URL (로그인·로그아웃은 인터셉터 제외 대상) */
	private static final String PW_CHANGE_URL = "/login/changePassword.do";
	private static final String PW_POLICY_URL = "/login/selectPasswordPolicy.do";

	@Resource(name = "loginService")
	private LoginService loginService;

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
		SessionUser user = SessionUtil.getUser(request);
		if (user == null) {
			NxResponse.sendError(response, NxErrorCode.SESSION_EXPIRED, "세션이 만료되었습니다. 다시 로그인하세요.");
			return false;
		}

		if (!loginService.isSessionValid(user.userNo(), SessionUtil.getUserVersion(request))) {
			LOGGER.info("계정 변경으로 세션 종료: user={}", user.userNo());
			SessionUtil.logout(request);
			NxResponse.sendError(response, NxErrorCode.SESSION_EXPIRED, "계정 정보가 변경되었습니다. 다시 로그인하세요.");
			return false;
		}

		String path = request.getRequestURI().substring(request.getContextPath().length());
		if (SessionUtil.isPwChgRequired(request) && !PW_CHANGE_URL.equals(path) && !PW_POLICY_URL.equals(path)) {
			NxResponse.sendError(response, NxErrorCode.BIZ_ERROR, "임시 비밀번호로 로그인했습니다. 비밀번호를 변경한 후 이용하세요.");
			return false;
		}

		Matcher m = PGM_URL.matcher(path);
		if (m.matches() && !loginService.hasPgmAuth(m.group(1), user.gwonhanCd())) {
			LOGGER.warn("화면 권한 없는 호출 차단: user={}, url={}", user.userNo(), path);
			AccessLogContext.blocked(request);
			NxResponse.sendError(response, NxErrorCode.BIZ_ERROR, "해당 화면을 사용할 권한이 없습니다.");
			return false;
		}
		return true;
	}
}
