package cg.ins.cmmn.uisim;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 룰 평가에 필요한 값 (사고 + 계약 + 청구 이력 조회 수단).
 *
 * @param sagoNo         사고번호
 * @param sagoDt         사고일자
 * @param cheongguAmt    청구금액
 * @param gyeyakDt       계약일
 * @param bojangHandoAmt 보장한도
 * @param history        같은 증권의 청구 건수 조회 (R02). 룰은 DB를 모르고 이 인터페이스만 안다
 */
public record UisimContext(
		  String sagoNo
		, LocalDate sagoDt
		, BigDecimal cheongguAmt
		, LocalDate gyeyakDt
		, BigDecimal bojangHandoAmt
		, ClaimHistory history) {

	/** 같은 증권의 청구 이력 */
	@FunctionalInterface
	public interface ClaimHistory {
		/** from ~ 사고일자 사이에 사고가 난 청구 건수 (이번 건 포함, 접수취소 제외) */
		int countSince(LocalDate from);
	}
}
