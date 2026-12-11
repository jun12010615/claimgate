package cg.ins.sg.sg01.service.impl;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import javax.annotation.Resource;

import org.egovframe.rte.fdl.cmmn.EgovAbstractServiceImpl;
import org.springframework.stereotype.Service;

import cg.cmmn.exception.BizException;
import cg.cmmn.nexacro.NxDataset;
import cg.cmmn.session.SessionUser;
import cg.ins.cmmn.InsComDAO;
import cg.ins.cmmn.SagoSangtae;
import cg.ins.cmmn.uisim.UisimEngine;
import cg.ins.sg.sg01.service.sg01_001_tService;

/**
 * <pre>
 * @title   사고 접수·배정
 * @desc    sg01_001_tServiceImpl
 * @package cg.ins.sg.sg01.service.impl
 * </pre>
 *
 * 저장 처리 순서 (한 트랜잭션, 하나라도 실패하면 전체 롤백)
 * <pre>
 *   행마다:  권한 → 현재 상태·버전 확인 → 입력값 검증 → 조건부 반영 → 반영 건수 확인 → 상태 이력
 *   행 순서: 삭제(접수취소) → 수정 → 등록
 * </pre>
 *
 * @since   2026. 12. 11.
 * =================== 변경 내역 ==================
 * 날짜              변경자      내용
 * ------------------------------------------------
 * 2026. 12. 11.     강준일      최초작성
 */
@Service("sg01_001_tService")
public class sg01_001_tServiceImpl extends EgovAbstractServiceImpl implements sg01_001_tService {

	/** 접수 내용 컬럼 (접수담당이 접수 상태에서만 수정 가능) */
	private static final String[] CONTENT_COLS = {
		"JEUNGGWON_NO", "PIBOHEOMJA_NM", "SAGO_DT", "SAGO_YUHYEONG_CD", "SAGO_NAEYONG", "CHEONGGU_AMT"
	};

	private static final DateTimeFormatter YMD = DateTimeFormatter.ofPattern("uuuuMMdd").withResolverStyle(ResolverStyle.STRICT);

	/** 조회 기간 최대 일수 (DB 부하 방지) */
	private static final int MAX_SEARCH_DAYS = 366;

	@Resource(name = "sg01_001_tDAO")
	private sg01_001_tDAO dao;

	@Resource(name = "insComDAO")
	private InsComDAO insComDAO;

	@Resource(name = "uisimEngine")
	private UisimEngine uisimEngine;

	@Override
	public List<Map<String, Object>> selectMain(Map<String, Object> map) {
		LocalDate from = parseYmd(map.get("JEOPSU_DT_FROM"));
		LocalDate to   = parseYmd(map.get("JEOPSU_DT_TO"));
		if (from == null || to == null) {
			throw new BizException("접수일자 조회기간은 필수입력항목입니다.");
		}
		if (from.isAfter(to)) {
			throw new BizException("접수일자 시작일이 종료일보다 클 수 없습니다.");
		}
		if (ChronoUnit.DAYS.between(from, to) > MAX_SEARCH_DAYS) {
			throw new BizException("조회기간은 최대 1년입니다.");
		}
		return dao.selectMain(map);
	}

	@Override
	public void saveMain(List<Map<String, Object>> dsMain, SessionUser user) {
		if (dsMain.isEmpty()) {
			throw new BizException("변경된 데이터가 존재하지 않습니다.");
		}
		for (Map<String, Object> row : dsMain) {
			if ("D".equals(row.get(NxDataset.ROWTYPE_KEY))) {
				chwisoRow(row, user);
			}
		}
		for (Map<String, Object> row : dsMain) {
			if ("U".equals(row.get(NxDataset.ROWTYPE_KEY))) {
				updateRow(row, user);
			}
		}
		for (Map<String, Object> row : dsMain) {
			if ("I".equals(row.get(NxDataset.ROWTYPE_KEY))) {
				insertRow(row, user);
			}
		}
	}

	/* ------------------------------------------------------------------ 등록 */

	private void insertRow(Map<String, Object> row, SessionUser user) {
		String label = label(row);
		requireGwonhan(user, label, "사고 접수", SessionUser.GWONHAN_JEOPSU, SessionUser.GWONHAN_ADMIN);

		Map<String, Object> no = dao.selectNewSagoNo();
		LocalDate today = parseYmd(no.get("TODAY"));
		Map<String, Object> gyeyak = validateContent(row, label, today);
		checkBytes(row, "PIBOHEOMJA_TEL", "연락처", 20, label);

		row.put("SAGO_NO", no.get("SAGO_NO"));
		row.put("JEOPSU_DT", no.get("TODAY"));   // 접수일자는 서버 일자
		dao.insertMain(row);
		insComDAO.insertSangtaeHist(row, null, SagoSangtae.JEOPSU, null);
		uisimEngine.evaluateAndSave(row, gyeyak);   // Gate 1
	}

	/* ------------------------------------------------------------------ 수정 / 배정 */

	private void updateRow(Map<String, Object> row, SessionUser user) {
		Map<String, Object> cur = loadCurrent(row);
		String label = label(cur);

		boolean contentChg = false;
		for (String col : CONTENT_COLS) {
			if (!sameValue(cur.get(col), row.get(col))) {
				contentChg = true;
				break;
			}
		}
		boolean damdangChg = !sameValue(cur.get("DAMDANG_NO"), row.get("DAMDANG_NO"));
		if (!contentChg && !damdangChg) {
			return;
		}

		SagoSangtae before = SagoSangtae.of((String) cur.get("SANGTAE_CD"));
		SagoSangtae after  = before;
		Map<String, Object> gyeyak = null;

		if (contentChg) {
			requireGwonhan(user, label, "접수 내용 수정", SessionUser.GWONHAN_JEOPSU, SessionUser.GWONHAN_ADMIN);
			if (before != SagoSangtae.JEOPSU) {
				throw new BizException("[" + label + "] 접수 상태에서만 접수 내용을 수정할 수 있습니다.");
			}
			gyeyak = validateContent(row, label, LocalDate.now());
		}
		if (damdangChg) {
			requireGwonhan(user, label, "손해사정사 배정", SessionUser.GWONHAN_TEAMJANG, SessionUser.GWONHAN_ADMIN);
			if (isBlank(row.get("DAMDANG_NO"))) {
				throw new BizException("[" + label + "] 배정을 해제할 수는 없습니다. 다른 손해사정사로 재배정하세요.");
			}
			SagoSangtae.checkTransit(before, SagoSangtae.BAEJEONG);
			if (dao.selectSajeongsaCnt(row) == 0) {
				throw new BizException("[" + label + "] 배정할 수 없는 손해사정사입니다. (본인 팀의 손해사정사만 배정 가능)");
			}
			after = SagoSangtae.BAEJEONG;
		}

		row.put("CONTENT_CHG_YN", contentChg ? "Y" : "N");
		row.put("DAMDANG_CHG_YN", damdangChg ? "Y" : "N");
		row.put("BEFORE_SANGTAE_CD", before.getCode());
		row.put("AFTER_SANGTAE_CD", after.getCode());

		if (dao.updateMain(row) != 1) {
			throw conflict(label);
		}
		if (contentChg) {
			uisimEngine.evaluateAndSave(row, gyeyak);   // 접수 내용이 바뀌면 Gate 1 재평가
		}
		if (damdangChg) {
			String sayu = (before == SagoSangtae.BAEJEONG)
					? "재배정 " + cur.get("DAMDANG_NO") + " → " + row.get("DAMDANG_NO")
					: "배정 " + row.get("DAMDANG_NO");
			insComDAO.insertSangtaeHist(row, before, after, sayu);
		}
	}

	/* ------------------------------------------------------------------ 접수취소 */

	private void chwisoRow(Map<String, Object> row, SessionUser user) {
		Map<String, Object> cur = loadCurrent(row);
		String label = label(cur);
		requireGwonhan(user, label, "접수 취소", SessionUser.GWONHAN_JEOPSU, SessionUser.GWONHAN_ADMIN);

		SagoSangtae before = SagoSangtae.of((String) cur.get("SANGTAE_CD"));
		SagoSangtae.checkTransit(before, SagoSangtae.JEOPSU_CHWISO);

		if (dao.updateChwiso(row) != 1) {
			throw conflict(label);
		}
		insComDAO.insertSangtaeHist(row, before, SagoSangtae.JEOPSU_CHWISO, "접수취소");
	}

	/* ------------------------------------------------------------------ 공통 */

	/** DB 현재값 조회 + 버전 확인. 클라이언트가 보낸 원본값(OrgRow)은 신뢰하지 않는다 */
	private Map<String, Object> loadCurrent(Map<String, Object> row) {
		if (isBlank(row.get("SAGO_NO"))) {
			throw new BizException("사고번호가 없는 행은 수정할 수 없습니다.");
		}
		Map<String, Object> cur = dao.selectSago(row);
		if (cur == null) {
			throw new BizException("[" + row.get("SAGO_NO") + "] 대상이 없거나 권한이 없습니다.");
		}
		if (!sameValue(cur.get("VERSION_NO"), row.get("VERSION_NO"))) {
			throw conflict(label(cur));
		}
		return cur;
	}

	private static BizException conflict(String label) {
		return new BizException("[" + label + "] 다른 사용자가 먼저 변경했습니다. 다시 조회한 후 처리하세요.");
	}

	/** 접수 내용 검증. 통과하면 해당 보험 계약을 돌려준다 (Gate 1 평가에 사용) */
	private Map<String, Object> validateContent(Map<String, Object> row, String label, LocalDate today) {
		required(row, "JEUNGGWON_NO", "증권번호", label);
		required(row, "PIBOHEOMJA_NM", "피보험자명", label);
		required(row, "SAGO_DT", "사고일자", label);
		required(row, "SAGO_YUHYEONG_CD", "사고유형", label);
		required(row, "CHEONGGU_AMT", "청구금액", label);

		checkBytes(row, "JEUNGGWON_NO", "증권번호", 20, label);
		checkBytes(row, "PIBOHEOMJA_NM", "피보험자명", 50, label);
		checkBytes(row, "SAGO_NAEYONG", "사고내용", 1000, label);

		LocalDate sagoDt = parseYmd(row.get("SAGO_DT"));
		if (sagoDt == null) {
			throw new BizException("[" + label + "] 사고일자 형식이 올바르지 않습니다.");
		}
		if (sagoDt.isAfter(today)) {
			throw new BizException("[" + label + "] 사고일자가 접수일자보다 클 수 없습니다.");
		}
		if (!insComDAO.isValidCode("SG020", row.get("SAGO_YUHYEONG_CD"))) {
			throw new BizException("[" + label + "] 사고유형 코드가 올바르지 않습니다.");
		}

		BigDecimal amt;
		try {
			amt = new BigDecimal(row.get("CHEONGGU_AMT").toString().trim());
		} catch (NumberFormatException e) {
			throw new BizException("[" + label + "] 청구금액은 숫자로 입력하세요.");
		}
		row.put("CHEONGGU_AMT", amt);
		if (amt.signum() < 0) {
			throw new BizException("[" + label + "] 청구금액은 0원 이상이어야 합니다.");
		}
		if (amt.stripTrailingZeros().scale() > 0) {
			throw new BizException("[" + label + "] 청구금액은 원 단위로 입력하세요.");
		}
		if (amt.precision() - amt.scale() > 15) {
			throw new BizException("[" + label + "] 청구금액이 너무 큽니다.");
		}

		// 보험 계약 검증: 존재 / 상품과 사고유형 일치 / 보장기간 내 사고
		Map<String, Object> gyeyak = insComDAO.selectGyeyak(String.valueOf(row.get("JEUNGGWON_NO")).trim());
		if (gyeyak == null) {
			throw new BizException("[" + label + "] 존재하지 않는 증권번호입니다.");
		}
		if (!String.valueOf(gyeyak.get("SANGPUM_GB")).equals(String.valueOf(row.get("SAGO_YUHYEONG_CD")))) {
			throw new BizException("[" + label + "] 사고유형이 계약 상품과 다릅니다.");
		}
		String sagoYmd = sagoDt.format(YMD);
		String start   = String.valueOf(gyeyak.get("BOJANG_START_DT"));
		String end     = String.valueOf(gyeyak.get("BOJANG_END_DT"));
		if (sagoYmd.compareTo(start) < 0 || sagoYmd.compareTo(end) > 0) {
			throw new BizException("[" + label + "] 사고일자가 보장기간(" + start + " ~ " + end + ")에 포함되지 않습니다.");
		}
		return gyeyak;
	}

	private static void requireGwonhan(SessionUser user, String label, String action, String... codes) {
		if (user == null || !user.hasGwonhan(codes)) {
			throw new BizException("[" + label + "] " + action + " 권한이 없습니다.");
		}
	}

	private static void required(Map<String, Object> row, String col, String nm, String label) {
		if (isBlank(row.get(col))) {
			throw new BizException("[" + label + "] " + nm + " 은(는) 필수입력항목입니다.");
		}
	}

	/** Oracle VARCHAR2는 바이트 기준 (UTF-8 한글 1자 = 3바이트) → 글자 수가 아니라 바이트로 검사 */
	private static void checkBytes(Map<String, Object> row, String col, String nm, int maxBytes, String label) {
		Object v = row.get(col);
		if (v != null && String.valueOf(v).getBytes(StandardCharsets.UTF_8).length > maxBytes) {
			throw new BizException("[" + label + "] " + nm + " 이(가) 너무 깁니다. (최대 " + maxBytes + "바이트, 한글 약 " + (maxBytes / 3) + "자)");
		}
	}

	private static String label(Map<String, Object> row) {
		Object sagoNo = row.get("SAGO_NO");
		return isBlank(sagoNo) ? "신규 - " + Objects.toString(row.get("PIBOHEOMJA_NM"), "") : String.valueOf(sagoNo);
	}

	/** null과 ""는 같은 값, 숫자는 크기로 비교 (1000 == 1000.00) */
	static boolean sameValue(Object a, Object b) {
		if (isBlank(a) && isBlank(b)) {
			return true;
		}
		if (isBlank(a) || isBlank(b)) {
			return false;
		}
		if (a instanceof Number || b instanceof Number) {
			try {
				return new BigDecimal(a.toString()).compareTo(new BigDecimal(b.toString())) == 0;
			} catch (NumberFormatException e) {
				return false;
			}
		}
		return a.toString().equals(b.toString());
	}

	private static boolean isBlank(Object o) {
		return o == null || o.toString().isBlank();
	}

	private static LocalDate parseYmd(Object o) {
		if (isBlank(o)) {
			return null;
		}
		try {
			return LocalDate.parse(o.toString().trim(), YMD);
		} catch (DateTimeParseException e) {
			return null;
		}
	}
}
