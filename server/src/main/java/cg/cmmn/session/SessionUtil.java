package cg.cmmn.session;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

/**
 * 세션 사용자 조회·등록. 사용자 식별은 반드시 여기서만 한다 (클라이언트가 보낸 USER_NO 금지).
 */
public final class SessionUtil {

	public static final String LOGIN_USER = "LOGIN_USER";

	private SessionUtil() {
	}

	public static SessionUser getUser(HttpServletRequest request) {
		HttpSession session = request.getSession(false);
		if (session == null) {
			return null;
		}
		Object o = session.getAttribute(LOGIN_USER);
		return (o instanceof SessionUser) ? (SessionUser) o : null;
	}

	/**
	 * 로그인 처리. 기존 세션을 버리고 새로 발급한다 (세션 고정 공격 방지).
	 */
	public static void login(HttpServletRequest request, SessionUser user) {
		HttpSession old = request.getSession(false);
		if (old != null) {
			old.invalidate();
		}
		request.getSession(true).setAttribute(LOGIN_USER, user);
	}

	public static void logout(HttpServletRequest request) {
		HttpSession session = request.getSession(false);
		if (session != null) {
			session.invalidate();
		}
	}
}
