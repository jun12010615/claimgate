package cg.cmmn.login.service;

/**
 * 본인 비밀번호 변경 결과.
 * <p>
 * 로그인과 같은 이유로 "현재 비밀번호 틀림"을 예외 대신 결과값으로 돌려준다:
 * 틀린 횟수(LOGIN_FAIL_CNT) 증가가 롤백되지 않아야, 로그인된 화면에서 비밀번호를 무한히 대입해 보는 것을 막을 수 있다.
 *
 * @param status       결과
 * @param newVersionNo 성공 시 바뀐 사용자 버전 (세션에 반영)
 */
public record PasswordChangeResult(Status status, long newVersionNo) {

	public enum Status { SUCCESS, WRONG_CURRENT, LOCKED }

	public static PasswordChangeResult success(long newVersionNo) {
		return new PasswordChangeResult(Status.SUCCESS, newVersionNo);
	}

	public static PasswordChangeResult wrongCurrent() {
		return new PasswordChangeResult(Status.WRONG_CURRENT, -1L);
	}

	public static PasswordChangeResult locked() {
		return new PasswordChangeResult(Status.LOCKED, -1L);
	}
}
