package cg.ins.cmmn;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * <pre>
 * @title   사고 상태 (공통코드 SG010) 와 허용 전이
 * @desc    상태를 바꾸는 모든 서비스는 {@link #checkTransit(SagoSangtae, SagoSangtae)}를 먼저 호출한다.
 *          화면 버튼 비활성화는 편의 기능일 뿐, 실제 규칙은 여기서 지킨다.
 * </pre>
 *
 * <pre>
 *   10 접수 ──배정──▶ 20 배정 ──심사시작──▶ 30 심사중 ──결재요청──▶ 40 결재요청
 *    │               │  ▲                    ▲                      │
 *    │               └──┘ 재배정              └────────반려───────────┤
 *    └─접수취소─▶ 99                                    승인(지급)  ├──▶ 50 지급대기 ──▶ 60 지급완료
 *                                                     승인(부지급) └──▶ 80 부지급종결
 * </pre>
 */
public enum SagoSangtae {

	JEOPSU("10", "접수"),
	BAEJEONG("20", "배정"),
	SIMSA("30", "심사중"),
	GYEOLJAE_YOCHEONG("40", "결재요청"),
	JIGEUP_DAEGI("50", "지급대기"),
	JIGEUP_WANRYO("60", "지급완료"),
	BUJIGEUP_JONGGYEOL("80", "부지급종결"),
	JEOPSU_CHWISO("99", "접수취소");

	private static final Map<SagoSangtae, Set<SagoSangtae>> NEXT = new EnumMap<>(SagoSangtae.class);

	static {
		NEXT.put(JEOPSU,            EnumSet.of(BAEJEONG, JEOPSU_CHWISO));
		NEXT.put(BAEJEONG,          EnumSet.of(BAEJEONG, SIMSA));
		NEXT.put(SIMSA,             EnumSet.of(GYEOLJAE_YOCHEONG));
		NEXT.put(GYEOLJAE_YOCHEONG, EnumSet.of(SIMSA, JIGEUP_DAEGI, BUJIGEUP_JONGGYEOL));
		NEXT.put(JIGEUP_DAEGI,      EnumSet.of(JIGEUP_WANRYO));
	}

	private final String code;
	private final String nm;

	SagoSangtae(String code, String nm) {
		this.code = code;
		this.nm = nm;
	}

	public String getCode() {
		return code;
	}

	public String getNm() {
		return nm;
	}

	public Set<SagoSangtae> nextStates() {
		return Collections.unmodifiableSet(NEXT.getOrDefault(this, EnumSet.noneOf(SagoSangtae.class)));
	}

	public boolean canTransit(SagoSangtae to) {
		return nextStates().contains(to);
	}

	public static SagoSangtae of(String code) {
		for (SagoSangtae s : values()) {
			if (s.code.equals(code)) {
				return s;
			}
		}
		throw new IllegalArgumentException("알 수 없는 사고 상태: " + code);
	}

	/** 허용되지 않은 전이면 업무 예외 */
	public static void checkTransit(SagoSangtae from, SagoSangtae to) {
		if (from == null || !from.canTransit(to)) {
			throw new cg.cmmn.exception.BizException(
					"'" + (from == null ? "-" : from.nm) + "' 상태에서는 '" + to.nm + "'(으)로 변경할 수 없습니다.");
		}
	}
}
