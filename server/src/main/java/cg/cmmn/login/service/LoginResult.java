package cg.cmmn.login.service;

import cg.cmmn.session.SessionUser;

/**
 * 로그인 결과.
 * <p>
 * 실패를 예외로 던지지 않고 결과값으로 돌려주는 이유:
 * 실패횟수 증가(UPDATE)와 같은 트랜잭션 안에서 예외를 던지면 그 증가분까지 롤백돼서
 * 계정 잠금이 영원히 동작하지 않는다.
 */
public record LoginResult(Status status, SessionUser user) {

	public enum Status { SUCCESS, FAIL, LOCKED }

	public static LoginResult success(SessionUser user) {
		return new LoginResult(Status.SUCCESS, user);
	}

	public static LoginResult fail() {
		return new LoginResult(Status.FAIL, null);
	}

	public static LoginResult locked() {
		return new LoginResult(Status.LOCKED, null);
	}

	public boolean isSuccess() {
		return status == Status.SUCCESS;
	}
}
