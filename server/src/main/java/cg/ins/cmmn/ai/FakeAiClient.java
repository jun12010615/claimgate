package cg.ins.cmmn.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import cg.ins.cmmn.ai.AiReview.Comparison;
import cg.ins.cmmn.ai.AiReview.Finding;
import cg.ins.cmmn.ai.AiReview.Severity;

/**
 * 테스트·오프라인용 가짜 AI (ai.provider=fake)
 *
 * 네트워크·비용 없이 늘 같은 답을 준다. 사고 내용의 첫 문장을 근거로 인용하므로
 * 서버의 "인용 확인" 로직이 실제로 원문과 대조하는지 검증할 수 있다.
 * 테스트는 아래 필드로 실패·거짓 인용 같은 상황을 만든다.
 */
@Component("fakeAiClient")
public class FakeAiClient implements AiClient {

	public static final String MODEL = "fake-model";

	private static final Pattern CLAIM = Pattern.compile("<claim_text>\\s*(.*?)\\s*</claim_text>", Pattern.DOTALL);
	private static final Pattern PAST  = Pattern.compile("<past_claim id=\"([^\"]+)\">.*?사고 내용: (.*?)\\n</past_claim>", Pattern.DOTALL);

	/** 호출 횟수 (캐시가 동작하면 늘지 않아야 함) */
	public volatile int callCount;
	/** 마지막으로 받은 입력 (마스킹 확인용) */
	public volatile String lastUserPrompt;
	/** 다음 호출 결과를 강제로 바꿈: null 이면 정상 */
	public volatile String forceRsltCd;
	/** true 면 원문에 없는 문장을 인용 (환각 흉내) */
	public volatile boolean fabricateQuote;
	/** 호출 시점에 트랜잭션·커넥션 동기화가 걸려 있었는지 (AI 호출 중 DB 커넥션을 잡으면 안 됨) */
	public volatile boolean lastCallInTx;
	/** 과거 비교의 id를 이 값으로 바꿈 (모델이 없는 id를 댄 상황 흉내). null 이면 실제 첫 과거 사고 id */
	public volatile String forcePastId;

	public void reset() {
		callCount = 0;
		lastUserPrompt = null;
		forceRsltCd = null;
		fabricateQuote = false;
		lastCallInTx = false;
		forcePastId = null;
	}

	@Override
	public Outcome review(String systemPrompt, String userPrompt) {
		callCount++;
		lastUserPrompt = userPrompt;
		lastCallInTx = TransactionSynchronizationManager.isSynchronizationActive()
				|| TransactionSynchronizationManager.isActualTransactionActive();

		if (RSLT_FAIL.equals(forceRsltCd)) {
			return Outcome.fail(MODEL, "AI 서비스와 통신하지 못했습니다. (시간 초과 또는 네트워크)");
		}
		if (RSLT_REFUSED.equals(forceRsltCd)) {
			return new Outcome(RSLT_REFUSED, null, MODEL, 10, 0, "AI가 이 요청에 대한 응답을 거절했습니다.");
		}

		Matcher m = CLAIM.matcher(userPrompt);
		String text = m.find() ? m.group(1) : "";
		String first = text.split("[.!?。]\\s*")[0].trim();

		List<Finding> findings = new ArrayList<>();
		findings.add(new Finding(Severity.M, "사고 경위의 시간·장소를 증빙으로 확인할 필요가 있습니다.",
				fabricateQuote ? "청구인은 사고 당시 음주 상태였다" : first));
		findings.add(new Finding(Severity.L, "계약 정보와 사고일의 관계를 확인하세요.", ""));

		// 과거 사고가 있으면 첫 과거 사고와 비교 1건 (이번 첫 문장 ↔ 과거 첫 문장)
		List<Comparison> comps = new ArrayList<>();
		Matcher pm = PAST.matcher(userPrompt);
		if (pm.find()) {
			String pastFirst = pm.group(2).split("[.!?。]\\s*")[0].trim();
			comps.add(new Comparison(forcePastId != null ? forcePastId : pm.group(1), Severity.M,
					"과거 사고와 비슷한 경위가 반복됩니다. 두 사고의 경위를 비교 확인하세요.",
					first, fabricateQuote ? "과거에는 자동차 사고였다고 진술함" : pastFirst));
		}

		AiReview review = new AiReview(
				"가짜 AI 요약: " + first,
				findings,
				List.of("사고 사실 확인서", "진료비 영수증"),
				List.of("사고 직후 누구에게 처음 알렸습니까?"),
				"사고 경위와 손해 내역을 증빙으로 확인한 뒤 담당자 확인 후 판단.",
				comps);
		return new Outcome(RSLT_OK, review, MODEL, 1200, 300, null);
	}
}
