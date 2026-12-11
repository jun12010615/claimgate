package cg.cmmn.login.service;

import cg.cmmn.session.SessionUser;

/**
 * 로그인 결과.
 * <p>
 * 실패를 예외로 던지지 않고 결과값으로 돌려주는 이유:
 * 실패횟수 증가(UPDATE)와 같은 트랜잭션 안에서 예외를 던지면 그 증가분까지 롤백돼서
 * 계정 잠금이 영원히 동작하지 않는다.
 *
 * @param status    결과
 * @param user      성공 시 세션 사용자
 * @param pwChgReq  임시 비밀번호로 로그인 (비밀번호 변경 강제)
 * @param versionNo 로그인 시점 CM_USER_M.VERSION_NO (세션에 보관 → 관리자 변경 시 세션 무효화)
 */
public record LoginResult(Status status, SessionUser user, boolean pwChgReq, long versionNo) {

	public enum Status { SUCCESS, FAIL, LOCKED }

	public static LoginResult success(SessionUser user, boolean pwChgReq, long versionNo) {
		return new LoginResult(Status.SUCCESS, user, pwChgReq, versionNo);
	}

	public static LoginResult fail() {
		return new LoginResult(Status.FAIL, null, false, -1L);
	}

	public static LoginResult locked() {
		return new LoginResult(Status.LOCKED, null, false, -1L);
	}

	public boolean isSuccess() {
		return status == Status.SUCCESS;
	}
}
