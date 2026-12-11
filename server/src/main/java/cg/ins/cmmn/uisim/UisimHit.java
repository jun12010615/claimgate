package cg.ins.cmmn.uisim;

/**
 * 룰 해당 결과 한 건.
 *
 * @param ruleCd  룰 코드
 * @param jeomsu  점수
 * @param geungeo 근거 문장 (예: "계약 후 12일 만에 발생한 사고 (기준 30일 이내)")
 */
public record UisimHit(String ruleCd, int jeomsu, String geungeo) {
}
