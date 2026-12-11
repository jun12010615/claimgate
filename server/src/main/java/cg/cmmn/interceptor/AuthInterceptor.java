package cg.cmmn.interceptor;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.servlet.HandlerInterceptor;

import cg.cmmn.login.service.LoginService;
import cg.cmmn.nexacro.NxErrorCode;
import cg.cmmn.nexacro.NxResponse;
import cg.cmmn.session.SessionUser;
import cg.cmmn.session.SessionUtil;

/**
 * <pre>
 * @title   세션·화면 권한 인터셉터
 * @desc    1) 세션 없음 → ErrorCode -9009 (클라이언트가 로그인 화면으로 이동)
 *          2) URL이 /{화면ID}/xxx.do 이면, 그 화면에 대한 메뉴 권한이 있는지 확인
 * </pre>
 *
 * 왜 URL로 권한을 확인하나
 * <ul>
 *   <li>규칙상 화면 ID가 URL에 들어간다 (/sg01_001_t/saveMain.do)</li>
 *   <li>메뉴에서 화면을 숨기는 것만으로는 부족하다 → 메뉴가 없는 사용자가 URL을 직접 호출해도 서버에서 막아야 함</li>
 *   <li>화면마다 권한 코드를 반복하지 않고 한 곳에서 처리</li>
 * </ul>
 */
public class AuthInterceptor implements HandlerInterceptor {

	private static final Logger LOGGER = LoggerFactory.getLogger(AuthInterceptor.class);

	/** /sg01_001_t/xxx.do → sg01_001_t */
	private static final Pattern PGM_URL = Pattern.compile("^/([a-z]{2}\\d{2}_\\d{3}_t)/[A-Za-z]+\\.do$");

	@Resource(name = "loginService")
	private LoginService loginService;

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
		SessionUser user = SessionUtil.getUser(request);
		if (user == null) {
			NxResponse.sendError(response, NxErrorCode.SESSION_EXPIRED, "세션이 만료되었습니다. 다시 로그인하세요.");
			return false;
		}

		String path = request.getRequestURI().substring(request.getContextPath().length());
		Matcher m = PGM_URL.matcher(path);
		if (m.matches() && !loginService.hasPgmAuth(m.group(1), user.gwonhanCd())) {
			LOGGER.warn("화면 권한 없는 호출 차단: user={}, url={}", user.userNo(), path);
			NxResponse.sendError(response, NxErrorCode.BIZ_ERROR, "해당 화면을 사용할 권한이 없습니다.");
			return false;
		}
		return true;
	}
}
