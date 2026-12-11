package cg.ins.cmmn.uisim;

import java.util.List;

/**
 * 룰 평가 결과 (점수 합, 등급, 해당 룰 목록).
 */
public record UisimResult(int totalJeomsu, UisimGrade grade, List<UisimHit> hits) {

	/** 점수 컬럼은 NUMBER(3), 등급 판단은 100점 만점 기준 */
	public static final int MAX_JEOMSU = 100;

	public static UisimResult of(List<UisimHit> hits) {
		int sum = 0;
		for (UisimHit h : hits) {
			sum += h.jeomsu();
		}
		int total = Math.min(sum, MAX_JEOMSU);
		return new UisimResult(total, UisimGrade.of(total), List.copyOf(hits));
	}
}
