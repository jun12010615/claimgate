package cg.ins.jg.jg01.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * <pre>
 * @title   일일 대사 판정 (지급지시 ↔ 은행 처리결과)
 * @desc    DB·트랜잭션과 분리한 순수 로직 → 모든 분류를 단위 테스트로 검증
 * </pre>
 *
 * 분류 (공통코드 JG020) — 지급번호 하나당 한 줄
 * <pre>
 *  지시 O, 결과 없음                    → 03 은행결과누락  (보냈는데 처리됐는지 모름 → 확인 필요)
 *  지시 O, 성공 결과 2건 이상           → 06 은행중복처리  (은행 쪽에서 두 번 나감 → 회수 필요)
 *  지시 O, 성공 1건, 금액 같음          → 01 일치          (이것만 지급완료로 확정)
 *  지시 O, 성공 1건, 금액 다름          → 02 금액불일치
 *  지시 O, 결과는 있으나 전부 실패      → 05 은행처리실패  (계좌 오류 등 → 재지급 검토)
 *  지시 X, 결과 있음                    → 04 지급지시누락  (우리가 지시하지 않은 돈이 나감 → 가장 위험)
 * </pre>
 *
 * 은행이 실패 후 재시도해서 "실패 1 + 성공 1"이 오는 건 정상이므로, 중복은 "성공" 결과만 센다.
 */
public final class DaesaMatcher {

	public static final String ILCHI        = "01";
	public static final String GEUMAEK      = "02";
	public static final String RSLT_NURAK   = "03";
	public static final String JISI_NURAK   = "04";
	public static final String CHEORI_SILPAE = "05";
	public static final String JUNGBOK      = "06";

	public static final String RSLT_SUCCESS = "00";

	private DaesaMatcher() {
	}

	/** 지급 지시 (우리 장부) */
	public record Order(String jigeupNo, BigDecimal amt) {
	}

	/** 은행 처리 결과 (은행 장부) */
	public record BankResult(String jigeupNo, BigDecimal amt, String rsltCd) {
	}

	/** 대사 결과 한 줄. jisiAmt: 지시 없으면 null, cheoriAmt: 성공 금액 합 (성공 없으면 null) */
	public record Result(String jigeupNo, BigDecimal jisiAmt, BigDecimal cheoriAmt, int georaeCnt, String code) {

		public boolean isIlchi() {
			return ILCHI.equals(code);
		}
	}

	public static List<Result> match(List<Order> orders, List<BankResult> bankResults) {
		Map<String, List<BankResult>> byNo = new LinkedHashMap<>();
		for (BankResult r : bankResults) {
			byNo.computeIfAbsent(r.jigeupNo(), k -> new ArrayList<>()).add(r);
		}

		List<Result> out = new ArrayList<>();
		for (Order o : orders) {
			List<BankResult> rs = byNo.remove(o.jigeupNo());
			out.add(classify(o.jigeupNo(), o.amt(), rs == null ? List.of() : rs));
		}
		// 지시 목록에 없는 은행 결과 = 우리가 지시하지 않은 처리
		for (Map.Entry<String, List<BankResult>> e : byNo.entrySet()) {
			out.add(new Result(e.getKey(), null, successSum(e.getValue()), e.getValue().size(), JISI_NURAK));
		}
		return out;
	}

	private static Result classify(String jigeupNo, BigDecimal jisiAmt, List<BankResult> rs) {
		if (rs.isEmpty()) {
			return new Result(jigeupNo, jisiAmt, null, 0, RSLT_NURAK);
		}
		long success = rs.stream().filter(r -> RSLT_SUCCESS.equals(r.rsltCd())).count();
		BigDecimal cheori = successSum(rs);

		String code;
		if (success >= 2) {
			code = JUNGBOK;
		} else if (success == 1) {
			code = jisiAmt.compareTo(cheori) == 0 ? ILCHI : GEUMAEK;
		} else {
			code = CHEORI_SILPAE;
		}
		return new Result(jigeupNo, jisiAmt, cheori, rs.size(), code);
	}

	private static BigDecimal successSum(List<BankResult> rs) {
		BigDecimal sum = null;
		for (BankResult r : rs) {
			if (RSLT_SUCCESS.equals(r.rsltCd())) {
				sum = (sum == null ? BigDecimal.ZERO : sum).add(r.amt());
			}
		}
		return sum;
	}
}
