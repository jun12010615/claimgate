package cg.cmmn.session;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

/**
 * 세션 사용자 조회·등록. 사용자 식별은 반드시 여기서만 한다 (클라이언트가 보낸 USER_NO 금지).
 *
 * 세션에 같이 두는 값
 * <ul>
 *   <li>{@link #USER_VERSION} : 로그인 시점의 CM_USER_M.VERSION_NO.
 *       관리자가 권한·팀·사용여부를 바꾸거나 비밀번호를 초기화하면 DB 버전이 올라가고,
 *       인터셉터가 다음 요청에서 이 값과 비교해 기존 세션을 끊는다.</li>
 *   <li>{@link #PW_CHG_REQ} : 임시 비밀번호로 로그인함 → 비밀번호 변경 전에는 다른 기능을 막는다.</li>
 * </ul>
 */
public final class SessionUtil {

	public static final String LOGIN_USER   = "LOGIN_USER";
	public static final String USER_VERSION = "USER_VERSION";
	public static final String PW_CHG_REQ   = "PW_CHG_REQ";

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
	public static void login(HttpServletRequest request, SessionUser user, long versionNo, boolean pwChgReq) {
		HttpSession old = request.getSession(false);
		if (old != null) {
			old.invalidate();
		}
		HttpSession session = request.getSession(true);
		session.setAttribute(LOGIN_USER, user);
		session.setAttribute(USER_VERSION, versionNo);
		session.setAttribute(PW_CHG_REQ, pwChgReq);
	}

	public static void logout(HttpServletRequest request) {
		HttpSession session = request.getSession(false);
		if (session != null) {
			session.invalidate();
		}
	}

	/** 로그인 시점 사용자 버전 (없으면 -1) */
	public static long getUserVersion(HttpServletRequest request) {
		HttpSession session = request.getSession(false);
		Object v = session == null ? null : session.getAttribute(USER_VERSION);
		return (v instanceof Long) ? (Long) v : -1L;
	}

	public static boolean isPwChgRequired(HttpServletRequest request) {
		HttpSession session = request.getSession(false);
		return session != null && Boolean.TRUE.equals(session.getAttribute(PW_CHG_REQ));
	}

	/** 본인이 비밀번호를 바꾼 뒤: 변경 강제 해제 + 새 버전 반영 (이 세션은 계속 사용) */
	public static void passwordChanged(HttpServletRequest request, long newVersionNo) {
		HttpSession session = request.getSession(false);
		if (session != null) {
			session.setAttribute(PW_CHG_REQ, Boolean.FALSE);
			session.setAttribute(USER_VERSION, newVersionNo);
		}
	}
}
