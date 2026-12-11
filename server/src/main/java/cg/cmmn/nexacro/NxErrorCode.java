package cg.cmmn.nexacro;

/**
 * <pre>
 * 넥사크로 응답 ErrorCode 규약 (클라이언트 gfnCallback과 맞춰야 함)
 *
 *   코드     의미                         클라이언트 처리
 *   0        정상                         화면 fnCallback 호출
 *   -1       예상 못 한 서버 오류          "서버 오류가 발생했습니다. (오류번호: xxx)"  원문은 서버 로그에만
 *   -111     업무 예외 (BizException)      서버 메시지 그대로 표시
 *   -9009    세션 없음/만료                알림 후 로그인 화면
 * </pre>
 */
public final class NxErrorCode {

	public static final String ERROR_CODE = "ErrorCode";
	public static final String ERROR_MSG  = "ErrorMsg";

	public static final int OK              = 0;
	public static final int SYSTEM_ERROR    = -1;
	public static final int BIZ_ERROR       = -111;
	public static final int SESSION_EXPIRED = -9009;

	private NxErrorCode() {
	}
}
