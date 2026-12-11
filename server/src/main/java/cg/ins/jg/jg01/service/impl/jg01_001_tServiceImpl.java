package cg.ins.jg.jg01.service.impl;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Resource;

import org.slf4j.LoggerFactory;
import org.slf4j.Logger;
import org.egovframe.rte.fdl.cmmn.EgovAbstractServiceImpl;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import cg.cmmn.exception.BizException;
import cg.cmmn.session.SessionUser;
import cg.cmmn.util.ValueUtil;
import cg.ins.cmmn.InsComDAO;
import cg.ins.cmmn.SagoSangtae;
import cg.ins.jg.jg01.service.DaesaMatcher;
import cg.ins.jg.jg01.service.jg01_001_tService;

/**
 * <pre>
 * @title   지급 현황·일일 대사
 * @desc    jg01_001_tServiceImpl
 * @package cg.ins.jg.jg01.service.impl
 * </pre>
 *
 * 지급 흐름
 * <pre>
 *  결재 승인 ─▶ 01 지급대기 ─[은행 전송]─▶ 02 지급요청 ─[은행 처리결과 적재]─▶ ─[대사]─┬▶ 03 지급완료 (일치만, 사고 50→60)
 *                                                                                       ├▶ 09 지급실패 (은행 처리실패)
 *                                                                                       └▶ 02 유지   (그 외 이상 → 담당자 확인)
 * </pre>
 *
 * 왜 "대사가 일치한 건만" 지급완료로 확정하나
 * <pre>
 *  은행 결과 파일만 믿고 상태를 바꾸면, 금액이 다르거나 두 번 처리된 건도 '완료'로 묻혀 버린다.
 *  우리 장부(지급지시)와 은행 장부(처리결과)를 서로 독립적으로 비교해서 맞는 것만 확정하고,
 *  나머지는 상태를 바꾸지 않은 채 이상 목록에 남긴다 → 사람이 확인할 때까지 닫히지 않는다.
 * </pre>
 *
 * 재실행 (같은 기준일로 다시 돌려도 결과가 같다)
 * <pre>
 *  1. 기준일 대사 행(JG_DAESA_M)을 잠가서 같은 날짜 대사가 동시에 돌지 않게 한다 (배치 + 화면 버튼)
 *  2. 결과(JG_DAESA_H)는 기준일 단위로 지우고 다시 쓴다
 *  3. 상태 변경은 조건부 UPDATE (02 → 03) 라서 두 번 돌아도 한 번만 바뀐다
 *  → 은행 결과가 늦게 도착한 날도 "다시 돌리면" 된다. 운영에서 가장 흔한 조치가 재실행이다.
 * </pre>
 *
 * @since   2026. 12. 11.
 * =================== 변경 내역 ==================
 * 날짜              변경자      내용
 * ------------------------------------------------
 * 2026. 12. 11.     강준일      최초작성
 */
@Service("jg01_001_tService")
public class jg01_001_tServiceImpl extends EgovAbstractServiceImpl implements jg01_001_tService {

	private static final Logger LOG = LoggerFactory.getLogger(jg01_001_tServiceImpl.class);

	private static final DateTimeFormatter YMD =
			DateTimeFormatter.ofPattern("uuuuMMdd").withResolverStyle(ResolverStyle.STRICT);

	@Resource(name = "jg01_001_tDAO")
	private jg01_001_tDAO dao;

	@Resource(name = "insComDAO")
	private InsComDAO insComDAO;

	@Override
	public List<Map<String, Object>> selectMain(Map<String, Object> map) {
		return dao.selectMain(map);
	}

	@Override
	public List<Map<String, Object>> selectDaesa(Map<String, Object> map) {
		parseDaesaDt(map);
		return dao.selectDaesa(map);
	}

	@Override
	public List<Map<String, Object>> selectDaesaM(Map<String, Object> map) {
		parseDaesaDt(map);
		return dao.selectDaesaM(map);
	}

	/* ------------------------------------------------------------------ 은행 전송 */

	@Override
	public int saveSend(Map<String, Object> p, SessionUser user) {
		requireAdmin(user, "은행 전송");
		int cnt = dao.updateSend(p);   // 조건부: 01 → 02 (두 번 눌러도 이미 02인 건은 다시 안 보냄)
		LOG.info("[지급] 은행 전송 {}건 (실행자 {})", cnt, user.userNo());
		return cnt;
	}

	/* ------------------------------------------------------------------ 대사 */

	@Override
	public Map<String, Object> saveDaesa(Map<String, Object> p, SessionUser user) {
		requireAdmin(user, "대사 실행");
		String daesaDt = parseDaesaDt(p);
		if (LocalDate.parse(daesaDt, YMD).isAfter(LocalDate.now())) {
			throw new BizException("[" + daesaDt + "] 미래 날짜는 대사할 수 없습니다.");
		}

		// 1. 기준일 대사 행 잠금 (없으면 만들고 잠금). 동시에 처음 만들면 한쪽은 키 중복 → 상대가 커밋한 행을 잠근다
		try {
			dao.insertDaesaM(p);
		} catch (DuplicateKeyException e) {
			// 이미 있음 (재실행) → 아래에서 잠금
		}
		dao.selectDaesaMForUpdate(p);

		// 2. 두 장부를 각각 읽어 판정 (판정은 DB와 분리된 순수 로직)
		List<DaesaMatcher.Order> orders = new ArrayList<>();
		for (Map<String, Object> r : dao.selectDaesaOrders(p)) {
			orders.add(new DaesaMatcher.Order((String) r.get("JIGEUP_NO"), ValueUtil.toDecimal(r.get("JIGEUP_AMT"))));
		}
		List<DaesaMatcher.BankResult> bank = new ArrayList<>();
		for (Map<String, Object> r : dao.selectDaesaBank(p)) {
			bank.add(new DaesaMatcher.BankResult((String) r.get("JIGEUP_NO"),
					ValueUtil.toDecimal(r.get("CHEORI_AMT")), (String) r.get("RSLT_CD")));
		}
		List<DaesaMatcher.Result> results = DaesaMatcher.match(orders, bank);

		// 3. 결과 기록 (기준일 단위로 지우고 다시)
		dao.deleteDaesaH(p);
		int ilchi = 0;
		int wanryo = 0;
		for (DaesaMatcher.Result r : results) {
			Map<String, Object> row = new HashMap<>();
			row.put("DAESA_DT", daesaDt);
			row.put("JIGEUP_NO", r.jigeupNo());
			row.put("JISI_AMT", r.jisiAmt());
			row.put("CHEORI_AMT", r.cheoriAmt());
			row.put("GEORAE_CNT", r.georaeCnt());
			row.put("DAESA_GYEOLGWA_CD", r.code());
			dao.insertDaesaH(row);

			// 4. 상태 반영: 일치 → 지급완료 확정, 은행 처리실패 → 지급실패, 그 외는 그대로 두고 이상 목록에 남김
			Map<String, Object> upd = auditMap(p, r.jigeupNo());
			if (r.isIlchi()) {
				ilchi++;
				if (dao.updateJigeupWanryo(upd) == 1) {
					completeSago(upd, daesaDt);
					wanryo++;
				}
			} else if (DaesaMatcher.CHEORI_SILPAE.equals(r.code())) {
				dao.updateJigeupSilpae(upd);
			}
		}

		// 5. 요약
		p.put("CHONG_CNT", results.size());
		p.put("ILCHI_CNT", ilchi);
		p.put("ICHANG_CNT", results.size() - ilchi);
		dao.updateDaesaM(p);

		LOG.info("[대사] 기준일 {} : 대상 {}건, 일치 {}건, 이상 {}건, 이번 실행 지급완료 {}건 (실행자 {})",
				daesaDt, results.size(), ilchi, results.size() - ilchi, wanryo, user.userNo());

		Map<String, Object> summary = new HashMap<>();
		summary.put("DAESA_DT", daesaDt);
		summary.put("CHONG_CNT", results.size());
		summary.put("ILCHI_CNT", ilchi);
		summary.put("ICHANG_CNT", results.size() - ilchi);
		summary.put("WANRYO_CNT", wanryo);
		return summary;
	}

	/** 지급완료 확정된 지급의 사고: 50 지급대기 → 60 지급완료 + 이력 */
	private void completeSago(Map<String, Object> upd, String daesaDt) {
		String sagoNo = dao.selectSagoNo(upd);
		upd.put("SAGO_NO", sagoNo);
		SagoSangtae.checkTransit(SagoSangtae.JIGEUP_DAEGI, SagoSangtae.JIGEUP_WANRYO);
		if (dao.updateSagoWanryo(upd) != 1) {
			// 지급은 02였는데 사고가 50이 아님 = 데이터 이상. 이 상태로 확정하지 않고 기준일 전체를 되돌린다
			throw new IllegalStateException("지급 " + upd.get("JIGEUP_NO") + "의 사고 " + sagoNo + "가 지급대기 상태가 아닙니다.");
		}
		insComDAO.insertSangtaeHist(upd, SagoSangtae.JIGEUP_DAEGI, SagoSangtae.JIGEUP_WANRYO,
				"지급완료 (대사 일치, 기준일 " + daesaDt + ")");
	}

	/* ------------------------------------------------------------------ 공통 */

	/** 감사 컬럼용 (session, PGM_ID) + 지급번호 */
	private static Map<String, Object> auditMap(Map<String, Object> p, String jigeupNo) {
		Map<String, Object> m = new HashMap<>();
		m.put("session", p.get("session"));
		m.put("PGM_ID", p.get("PGM_ID"));
		m.put("JIGEUP_NO", jigeupNo);
		return m;
	}

	/** DAESA_DT 필수 + 실제 날짜 (YYYYMMDD) */
	private static String parseDaesaDt(Map<String, Object> p) {
		Object v = p.get("DAESA_DT");
		if (ValueUtil.isBlank(v)) {
			throw new BizException("대사 기준일 은(는) 필수입력항목입니다.");
		}
		String dt = v.toString().trim();
		try {
			LocalDate.parse(dt, YMD);
		} catch (DateTimeParseException e) {
			throw new BizException("대사 기준일이 올바른 날짜가 아닙니다. (" + dt + ")");
		}
		p.put("DAESA_DT", dt);
		return dt;
	}

	private static void requireAdmin(SessionUser user, String action) {
		if (user == null || !user.hasGwonhan(SessionUser.GWONHAN_ADMIN)) {
			throw new BizException(action + " 권한이 없습니다. (관리자만 실행할 수 있습니다)");
		}
	}
}
