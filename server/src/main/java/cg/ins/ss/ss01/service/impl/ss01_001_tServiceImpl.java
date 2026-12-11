package cg.ins.ss.ss01.service.impl;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import javax.annotation.Resource;

import org.egovframe.rte.fdl.cmmn.EgovAbstractServiceImpl;
import org.springframework.stereotype.Service;

import cg.cmmn.exception.BizException;
import cg.cmmn.session.SessionUser;
import cg.cmmn.util.ValueUtil;
import cg.ins.cmmn.InsComDAO;
import cg.ins.cmmn.SagoSangtae;
import cg.ins.ss.ss01.service.ss01_001_tService;

/**
 * <pre>
 * @title   심사 등록 (손해사정사)
 * @desc    ss01_001_tServiceImpl
 * @package cg.ins.ss.ss01.service.impl
 * </pre>
 *
 * 처리 순서 (저장 공통)
 * <pre>
 *  1. 권한 (손해사정사만 저장, 관리자는 조회만 → 심사자 = 배정된 사정사로 고정해야 결재의 4-eyes가 의미 있음)
 *  2. 현재값을 DB에서 읽어 담당자·상태·버전 확인 (화면 값 불신)
 *  3. 입력 검증 → 지급예정액은 서버가 계산 (지급: 손해액 - 자기부담금, 부지급: 0)
 *  4. 사고 행 조건부 UPDATE (기대 상태 + 버전 + 담당자) → 1건이 아니면 예외
 *  5. 심사 행 UPDATE, 없으면 INSERT (4번을 통과한 요청만 오므로 경합 없음)
 *  6. 상태가 바뀌면 이력
 * </pre>
 *
 * 왜 지급예정액을 서버가 계산하나
 * <pre>
 *  결재(ss01_002_t)는 "금액은 DB의 심사 결과"를 믿고 지급 지시를 만든다.
 *  그 값이 화면에서 온 숫자라면 Gate 2의 금액 방어가 처음부터 뚫린다 → 계산 규칙은 한 곳(서버)에만 둔다.
 * </pre>
 *
 * @since   2026. 12. 11.
 * =================== 변경 내역 ==================
 * 날짜              변경자      내용
 * ------------------------------------------------
 * 2026. 12. 11.     강준일      최초작성
 */
@Service("ss01_001_tService")
public class ss01_001_tServiceImpl extends EgovAbstractServiceImpl implements ss01_001_tService {

	private static final String GYEOLGWA_JIGEUP   = "01";
	private static final String GYEOLGWA_BUJIGEUP = "02";

	private static final int MAX_UIGYEON_BYTES = 2000;

	@Resource(name = "ss01_001_tDAO")
	private ss01_001_tDAO dao;

	@Resource(name = "insComDAO")
	private InsComDAO insComDAO;

	@Override
	public List<Map<String, Object>> selectMain(Map<String, Object> map) {
		return dao.selectMain(map);
	}

	/* ------------------------------------------------------------------ 심사 시작 */

	@Override
	public void saveStart(Map<String, Object> p, SessionUser user) {
		String sagoNo = prepare(p, user, "심사 시작");
		SagoSangtae before = loadCurrent(p, user, sagoNo);
		SagoSangtae.checkTransit(before, SagoSangtae.SIMSA);
		if (before != SagoSangtae.BAEJEONG) {
			throw new BizException("[" + sagoNo + "] 배정 상태에서만 심사를 시작할 수 있습니다. (현재: " + before.getNm() + ")");
		}

		changeState(p, sagoNo, before, SagoSangtae.SIMSA);
		insComDAO.insertSangtaeHist(p, before, SagoSangtae.SIMSA, "심사 시작");
	}

	/* ------------------------------------------------------------------ 저장 */

	@Override
	public void saveMain(Map<String, Object> p, SessionUser user) {
		String sagoNo = prepare(p, user, "저장");
		Map<String, Object> cur = loadSimsaTarget(p, user, sagoNo);
		validateSimsa(p, cur, sagoNo, false);

		changeState(p, sagoNo, SagoSangtae.SIMSA, SagoSangtae.SIMSA);   // 버전만 올림
		upsertSimsa(p);
	}

	/* ------------------------------------------------------------------ 결재요청 */

	@Override
	public void saveRequest(Map<String, Object> p, SessionUser user) {
		String sagoNo = prepare(p, user, "결재요청");
		Map<String, Object> cur = loadSimsaTarget(p, user, sagoNo);
		SagoSangtae.checkTransit(SagoSangtae.SIMSA, SagoSangtae.GYEOLJAE_YOCHEONG);
		validateSimsa(p, cur, sagoNo, true);

		changeState(p, sagoNo, SagoSangtae.SIMSA, SagoSangtae.GYEOLJAE_YOCHEONG);
		upsertSimsa(p);

		String gyeolgwa = GYEOLGWA_JIGEUP.equals(p.get("SIMSA_GYEOLGWA_CD"))
				? "지급 " + won((BigDecimal) p.get("JIGEUP_YEJEONG_AMT")) + "원"
				: "부지급";
		insComDAO.insertSangtaeHist(p, SagoSangtae.SIMSA, SagoSangtae.GYEOLJAE_YOCHEONG, "결재요청 (" + gyeolgwa + ")");
	}

	/* ------------------------------------------------------------------ 검증 */

	/**
	 * 심사 내용 검증 + 서버 계산 (p에 숫자·지급예정액을 채워 넣음)
	 * @param forRequest 결재요청이면 true → 결과·의견 필수, 지급이면 0원 초과
	 */
	private void validateSimsa(Map<String, Object> p, Map<String, Object> cur, String sagoNo, boolean forRequest) {
		BigDecimal sonhae = amount(p, "SONHAE_AMT", "손해액", sagoNo);
		BigDecimal jagi   = amount(p, "JAGI_BUDAM_AMT", "자기부담금", sagoNo);
		if (jagi.compareTo(sonhae) > 0) {
			throw new BizException("[" + sagoNo + "] 자기부담금이 손해액보다 클 수 없습니다.");
		}

		Object gyeolgwa = p.get("SIMSA_GYEOLGWA_CD");
		if (ValueUtil.isBlank(gyeolgwa)) {
			if (forRequest) {
				throw new BizException("[" + sagoNo + "] 심사 결과(지급/부지급)를 선택해야 결재요청할 수 있습니다.");
			}
			p.put("SIMSA_GYEOLGWA_CD", null);
		} else if (!GYEOLGWA_JIGEUP.equals(gyeolgwa) && !GYEOLGWA_BUJIGEUP.equals(gyeolgwa)) {
			throw new BizException("[" + sagoNo + "] 심사 결과 코드가 올바르지 않습니다.");
		}

		// 지급예정액: 서버 계산 (화면에서 온 값은 덮어씀)
		BigDecimal yejeong = GYEOLGWA_JIGEUP.equals(gyeolgwa) ? sonhae.subtract(jagi) : BigDecimal.ZERO;
		p.put("JIGEUP_YEJEONG_AMT", yejeong);

		BigDecimal hando = ValueUtil.toDecimal(cur.get("BOJANG_HANDO_AMT"));
		if (hando != null && yejeong.compareTo(hando) > 0) {
			throw new BizException("[" + sagoNo + "] 지급예정액(" + won(yejeong)
					+ "원)이 계약 보장한도(" + won(hando) + "원)를 넘습니다.");
		}

		Object uigyeon = p.get("SIMSA_UIGYEON");
		if (ValueUtil.utf8Bytes(uigyeon) > MAX_UIGYEON_BYTES) {
			throw new BizException("[" + sagoNo + "] 심사의견이 너무 깁니다. (한글 약 666자)");
		}

		if (forRequest) {
			if (ValueUtil.isBlank(uigyeon)) {
				throw new BizException("[" + sagoNo + "] 심사의견은(는) 필수입력항목입니다.");
			}
			if (GYEOLGWA_JIGEUP.equals(gyeolgwa) && yejeong.signum() <= 0) {
				throw new BizException("[" + sagoNo + "] 지급 결과인데 지급예정액이 0원입니다. 손해액·자기부담금을 확인하세요.");
			}
		}
	}

	/** 금액 입력값 → BigDecimal (빈 값은 0, 음수·소수·15자리 초과 거부) */
	private static BigDecimal amount(Map<String, Object> p, String col, String nm, String sagoNo) {
		Object v = p.get(col);
		BigDecimal amt;
		try {
			amt = ValueUtil.isBlank(v) ? BigDecimal.ZERO : new BigDecimal(v.toString().trim());
		} catch (NumberFormatException e) {
			throw new BizException("[" + sagoNo + "] " + nm + "은(는) 숫자로 입력하세요.");
		}
		if (amt.signum() < 0) {
			throw new BizException("[" + sagoNo + "] " + nm + "은(는) 0원 이상이어야 합니다.");
		}
		if (amt.stripTrailingZeros().scale() > 0) {
			throw new BizException("[" + sagoNo + "] " + nm + "은(는) 원 단위로 입력하세요.");
		}
		if (amt.precision() - amt.scale() > 15) {
			throw new BizException("[" + sagoNo + "] " + nm + "이(가) 너무 큽니다.");
		}
		amt = amt.setScale(0);
		p.put(col, amt);
		return amt;
	}

	/* ------------------------------------------------------------------ 공통 */

	/** 권한 + 사고번호 */
	private static String prepare(Map<String, Object> p, SessionUser user, String action) {
		if (user == null || !user.hasGwonhan(SessionUser.GWONHAN_SAJEONGSA)) {
			throw new BizException(action + " 권한이 없습니다. (배정된 손해사정사만 심사할 수 있습니다)");
		}
		Object sagoNo = p.get("SAGO_NO");
		if (ValueUtil.isBlank(sagoNo)) {
			throw new BizException("사고번호 은(는) 필수입력항목입니다.");
		}
		return sagoNo.toString().trim();
	}

	/** 현재값: 담당자·버전 확인 후 현재 상태 반환 */
	private SagoSangtae loadCurrent(Map<String, Object> p, SessionUser user, String sagoNo) {
		return SagoSangtae.of((String) loadMine(p, user, sagoNo).get("SANGTAE_CD"));
	}

	/** 심사 내용 저장·결재요청 대상: 심사중(30)이어야 함 */
	private Map<String, Object> loadSimsaTarget(Map<String, Object> p, SessionUser user, String sagoNo) {
		Map<String, Object> cur = loadMine(p, user, sagoNo);
		SagoSangtae now = SagoSangtae.of((String) cur.get("SANGTAE_CD"));
		if (now != SagoSangtae.SIMSA) {
			throw new BizException("[" + sagoNo + "] 심사중 상태에서만 심사 내용을 저장할 수 있습니다. (현재: " + now.getNm() + ")");
		}
		return cur;
	}

	/** 내 배정 건인지 + 버전 (권한 없음/대상 없음은 같은 메시지) */
	private Map<String, Object> loadMine(Map<String, Object> p, SessionUser user, String sagoNo) {
		Map<String, Object> cur = dao.selectSago(p);
		if (cur == null || !user.userNo().equals(cur.get("DAMDANG_NO"))) {
			throw new BizException("[" + sagoNo + "] 대상이 없거나 권한이 없습니다.");
		}
		if (!ValueUtil.sameValue(cur.get("VERSION_NO"), p.get("VERSION_NO"))) {
			throw conflict(sagoNo);
		}
		return cur;
	}

	/** 사고 행 조건부 UPDATE (기대 상태 + 버전 + 담당자) */
	private void changeState(Map<String, Object> p, String sagoNo, SagoSangtae before, SagoSangtae after) {
		p.put("BEFORE_SANGTAE_CD", before.getCode());
		p.put("AFTER_SANGTAE_CD", after.getCode());
		if (dao.updateSangtae(p) != 1) {
			throw conflict(sagoNo);
		}
	}

	/** 심사 행: 있으면 UPDATE, 없으면 INSERT. 심사자 = 세션 사용자 */
	private void upsertSimsa(Map<String, Object> p) {
		if (dao.updateSimsa(p) == 0) {
			dao.insertSimsa(p);
		}
	}

	private static String won(BigDecimal amt) {
		return String.format("%,d", amt.toBigInteger());
	}

	private static BizException conflict(String sagoNo) {
		return new BizException("[" + sagoNo + "] 다른 사용자가 먼저 처리했습니다. 다시 조회한 후 확인하세요.");
	}
}
