package cg.cmmn.exception;

import cg.cmmn.nexacro.NxErrorCode;

/**
 * <pre>
 * @title   업무 예외
 * @desc    사용자에게 그대로 보여 줄 메시지를 담는다 (ErrorCode -111).
 *          RuntimeException이라 @Transactional 기본 설정에서도 롤백된다.
 *          (checked 예외로 만들면 rollback-for 설정이 빠졌을 때 부분 커밋이 생김)
 * </pre>
 *
 * 메시지 작성 규칙
 * <ul>
 *   <li>사용자가 읽는 문장 (SQL, 테이블명, 스택 금지)</li>
 *   <li>권한 없음과 대상 없음은 구분하지 않는다 → 데이터 존재 여부 노출 방지</li>
 * </ul>
 */
public class BizException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	private final int code;

	public BizException(String message) {
		this(message, NxErrorCode.BIZ_ERROR);
	}

	public BizException(String message, int code) {
		super(message);
		this.code = code;
	}

	public int getCode() {
		return code;
	}
}
