package cg.cmmn.nexacro;

/**
 * 넥사크로 통신 포맷이 잘못된 경우 (파싱 실패, 알 수 없는 행 상태, 크기 초과 등).
 * 클라이언트에는 공통 오류(-1)로 내려가고, 원인은 서버 로그에만 남는다.
 */
public class NxProtocolException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public NxProtocolException(String message) {
		super(message);
	}

	public NxProtocolException(String message, Throwable cause) {
		super(message, cause);
	}
}
