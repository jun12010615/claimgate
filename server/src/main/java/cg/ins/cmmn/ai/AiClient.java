package cg.ins.cmmn.ai;

/**
 * AI 심사 보조 호출 (구현 교체 가능: Claude / 테스트용 가짜)
 *
 * 구현은 예외를 던지지 않고 결과 코드로 돌려준다.
 * AI가 실패해도 심사 업무는 그대로 진행돼야 하므로, 실패도 "정상적인 결과의 한 종류"로 다룬다.
 */
public interface AiClient {

	String RSLT_OK      = "01";
	String RSLT_FAIL    = "02";
	String RSLT_REFUSED = "03";

	/**
	 * @param systemPrompt 역할·규칙 (버전 관리되는 고정 문장)
	 * @param userPrompt   이번 사고 자료 (마스킹 후)
	 */
	Outcome review(String systemPrompt, String userPrompt);

	/**
	 * @param rsltCd   SS020 (01 완료 / 02 실패 / 03 응답거절)
	 * @param review   완료일 때만
	 * @param modelId  실제 응답한 모델 (fallback이면 원래 요청과 다를 수 있음)
	 * @param errorMsg 사용자에게 보여줄 실패 사유 (키·원문 포함 금지)
	 */
	record Outcome(String rsltCd, AiReview review, String modelId, long inTokens, long outTokens, String errorMsg) {

		public static Outcome fail(String modelId, String msg) {
			return new Outcome(RSLT_FAIL, null, modelId, 0, 0, msg);
		}
	}
}
