package cg.ins.cmmn.ai;

/**
 * AI가 근거로 든 인용이 사고 내용 원문에 실제로 있는지 확인 (환각 방어).
 *
 * 공백·줄바꿈·문장부호 차이는 무시하고 비교한다. 원문에 없으면 그 항목은 지우지 않고
 * "원문에서 확인되지 않은 인용"으로 표시만 한다 → 판단은 사람이, 근거의 신뢰도는 시스템이 알려줌.
 */
public final class QuoteVerifier {

	private QuoteVerifier() {
	}

	/** @return 인용이 비었으면 null (해당 없음), 원문에 있으면 "Y", 없으면 "N" */
	public static String check(String source, String quote) {
		if (quote == null || quote.isBlank()) {
			return null;
		}
		String q = normalize(quote);
		if (q.isEmpty()) {
			return null;
		}
		return normalize(source).contains(q) ? "Y" : "N";
	}

	private static String normalize(String s) {
		if (s == null) {
			return "";
		}
		return s.replaceAll("[\\s\\p{Punct}“”‘’·…]", "");
	}
}
