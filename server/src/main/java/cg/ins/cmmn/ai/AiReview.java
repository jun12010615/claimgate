package cg.ins.cmmn.ai;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

/**
 * AI 심사 보조 응답 형식 (구조화 출력).
 *
 * 이 클래스에서 JSON 스키마를 만들어 API에 넘기므로, 모델은 이 형식 그대로만 답한다
 * → 자유 문장을 파싱하다 깨지는 일이 없다. 설명(description)은 모델이 읽는 지시문이다.
 */
public record AiReview(

		@JsonPropertyDescription("사고 요약. 3문장 이내, 사실만.")
		String summary,

		@JsonPropertyDescription("확인 필요 사항: 사고 내용 안의 모순, 계약 정보와 맞지 않는 점, 모호해서 확인이 필요한 점. 최대 5개. 없으면 빈 배열.")
		List<Finding> findings,

		@JsonPropertyDescription("추가로 받아야 할 서류. 최대 5개.")
		List<String> requiredDocuments,

		@JsonPropertyDescription("청구인에게 물어볼 확인 질문. 최대 5개.")
		List<String> questions,

		@JsonPropertyDescription("심사의견 초안. 사실 관계와 확인 계획 위주, 600자 이내. 지급·부지급 결론을 쓰지 말고 '담당자 확인 후 판단'으로 맺는다.")
		String opinionDraft,

		@JsonPropertyDescription("같은 증권의 과거 사고(<past_claims>)와 비교해 확인이 필요한 점: 비슷한 경위·부위·장소의 반복, 이번 진술과 과거 진술의 모순. 최대 3개. 과거 사고가 없거나 짚을 점이 없으면 빈 배열.")
		List<Comparison> pastComparisons) {

	/** 확인 필요 사항 1건 */
	public record Finding(

			@JsonPropertyDescription("중요도: H 높음(금액·책임 판단에 직접 영향), M 보통, L 낮음")
			Severity severity,

			@JsonPropertyDescription("무엇이 왜 확인이 필요한지 한두 문장")
			String content,

			@JsonPropertyDescription("근거가 되는 사고 내용 원문을 글자 그대로 한 문장 이내로 옮김. 원문에 근거가 없으면(계약 정보 등) 빈 문자열")
			String quote) {
	}

	/** 과거 사고와 비교한 확인 사항 1건 */
	public record Comparison(

			@JsonPropertyDescription("비교한 과거 사고의 id (<past_claim id=\"P1\"> 의 P1 등)")
			String pastId,

			@JsonPropertyDescription("중요도: H 높음(이번 진술과 과거 진술이 정면으로 모순 등), M 보통(같은 유형 반복), L 낮음")
			Severity severity,

			@JsonPropertyDescription("무엇이 어떻게 반복되거나 맞지 않는지 한두 문장. 사기라고 단정하지 않는다.")
			String content,

			@JsonPropertyDescription("이번 사고 내용(<claim_text>) 원문을 글자 그대로 한 문장 이내로 옮김. 없으면 빈 문자열")
			String quote,

			@JsonPropertyDescription("그 과거 사고 내용 원문을 글자 그대로 한 문장 이내로 옮김. 없으면 빈 문자열")
			String pastQuote) {
	}

	public enum Severity { H, M, L }
}
