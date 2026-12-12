package cg.cmmn.home.service.impl;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Resource;

import org.egovframe.rte.fdl.cmmn.EgovAbstractServiceImpl;
import org.springframework.stereotype.Service;

import cg.cmmn.home.service.HomeService;
import cg.cmmn.session.SessionUser;

/**
 * <pre>
 * @title   홈 "내 할 일"
 * @desc    HomeServiceImpl
 * </pre>
 *
 * 로그인하면 "지금 내가 처리해야 할 건이 몇 건이고, 어디서 처리하는지"를 바로 보여 준다.
 * <ul>
 *   <li>접수담당(01) : 배정 전 접수 건(수정·취소 가능) / 오늘 접수한 건</li>
 *   <li>손해사정사(02): 심사 시작 대기(20) / 심사 중(30, 반려 건 별도 표시) / 결재 대기(40, 내가 올린 건)</li>
 *   <li>심사팀장(03) : 배정 대기(10) / 우리 팀 결재 대기(40, 고위험 건 별도 표시)</li>
 *   <li>관리자(09)   : 은행 전송 대기(지급 01) / 대사 대기(지급 02) / 최근 대사 이상 건</li>
 * </ul>
 *
 * 설계 포인트
 * <ul>
 *   <li><b>홈 숫자 = 카드를 눌러 열린 화면의 건수</b>: 조건을 각 화면 조회 조건과 같게 하고,
 *       그 조건을 SCH_PARAM으로 내려 화면이 같은 조건으로 바로 조회하게 한다</li>
 *   <li>건수만 돌려준다 (사고번호·이름 없음) → 개인정보를 다루지 않는 가벼운 조회</li>
 *   <li>조회 범위는 세션 역할·사번·팀으로만 정한다 (클라이언트 값 사용 안 함)</li>
 * </ul>
 *
 * @since   2026. 12. 12.
 * =================== 변경 내역 ==================
 * 날짜              변경자      내용
 * ------------------------------------------------
 * 2026. 12. 12.     강준일      최초작성
 */
@Service("homeService")
public class HomeServiceImpl extends EgovAbstractServiceImpl implements HomeService {

	private static final DateTimeFormatter YMD = DateTimeFormatter.BASIC_ISO_DATE;

	/** 사고 접수·배정 화면의 조회 한도(1년)와 맞춤 → 홈 숫자와 화면 건수가 어긋나지 않게 */
	private static final int JEOPSU_DAYS = 365;

	@Resource(name = "homeDAO")
	private HomeDAO dao;

	@Override
	public List<Map<String, Object>> selectMyTask(Map<String, Object> map, SessionUser user) {
		LocalDate today = LocalDate.now();
		String todayYmd = today.format(YMD);
		String fromYmd  = today.minusDays(JEOPSU_DAYS).format(YMD);
		map.put("TODAY", todayYmd);
		map.put("JEOPSU_DT_FROM", fromYmd);

		List<Map<String, Object>> tasks = new ArrayList<>();
		switch (user.gwonhanCd()) {
			case SessionUser.GWONHAN_JEOPSU: {
				Map<String, Object> j = dao.selectJeopsuCnt(map);
				int hCnt = toInt(j.get("H_CNT"));
				tasks.add(task("JEOPSU", "배정 전 접수 건", toInt(j.get("CNT")),
						"아직 수정·접수취소할 수 있는 건" + (hCnt > 0 ? " · 고위험 " + hCnt + "건" : ""), hCnt > 0,
						"sg01_001_t", "SANGTAE_CD=10&JEOPSU_DT_FROM=" + fromYmd));
				tasks.add(task("JEOPSU_TODAY", "오늘 접수한 건", dao.selectTodayJeopsuCnt(map),
						"오늘 등록한 사고 (접수취소 제외)", false,
						"sg01_001_t", "SANGTAE_CD=&JEOPSU_DT_FROM=" + todayYmd));
				break;
			}
			case SessionUser.GWONHAN_SAJEONGSA: {
				Map<String, Object> s = dao.selectSimsaCnt(map);
				int banryeo = toInt(s.get("BANRYEO_CNT"));
				tasks.add(task("SIMSA_START", "심사 시작 대기", toInt(s.get("CNT_20")),
						"나에게 배정된 건 · [심사 시작]을 눌러 주세요", false,
						"ss01_001_t", "SANGTAE_CD=20"));
				tasks.add(task("SIMSA_ING", "심사 중", toInt(s.get("CNT_30")),
						banryeo > 0 ? "⚠ 반려되어 돌아온 건 " + banryeo + "건 · 반려 사유를 확인하세요" : "손해액 산정 후 결재요청", banryeo > 0,
						"ss01_001_t", "SANGTAE_CD=30"));
				tasks.add(task("SIMSA_REQ", "결재 대기 중", toInt(s.get("CNT_40")),
						"내가 결재요청한 건 (팀장 결재 대기)", false,
						"ss01_001_t", "SANGTAE_CD=40"));
				break;
			}
			case SessionUser.GWONHAN_TEAMJANG: {
				Map<String, Object> j = dao.selectJeopsuCnt(map);
				int jhCnt = toInt(j.get("H_CNT"));
				tasks.add(task("BAEJEONG", "배정 대기", toInt(j.get("CNT")),
						"담당 손해사정사를 정해 주세요" + (jhCnt > 0 ? " · 고위험 " + jhCnt + "건" : ""), jhCnt > 0,
						"sg01_001_t", "SANGTAE_CD=10&MI_BAEJEONG_YN=Y&JEOPSU_DT_FROM=" + fromYmd));
				Map<String, Object> g = dao.selectGyeoljaeCnt(map);
				int ghCnt = toInt(g.get("H_CNT"));
				tasks.add(task("GYEOLJAE", "결재 대기", toInt(g.get("CNT")),
						"우리 팀 결재요청" + (ghCnt > 0 ? " · ⚠ 고위험 " + ghCnt + "건 (확인 사유 필요)" : ""), ghCnt > 0,
						"ss01_002_t", "SANGTAE_CD=40"));
				break;
			}
			case SessionUser.GWONHAN_ADMIN: {
				Map<String, Object> p = dao.selectJigeupCnt(map);
				tasks.add(task("SEND", "은행 전송 대기", toInt(p.get("CNT_01")),
						"결재 승인된 지급 지시 · ① 은행 전송", false,
						"jg01_001_t", "JIGEUP_SANGTAE_CD=01"));
				// 대사 대기 카드는 "가장 오래된 전송일"을 대사 기준일로 열어 준다 (오늘 날짜로 대사하는 실수 방지)
				String minDt = (String) p.get("MIN_YOCHEONG_DT");
				tasks.add(task("DAESA_WAIT", "대사 대기", toInt(p.get("CNT_02")),
						minDt == null ? "" : "가장 오래된 전송일 " + fmt(minDt) + " · ③ 대사 실행", false,
						"jg01_001_t", "JIGEUP_SANGTAE_CD=02" + (minDt == null ? "" : "&DAESA_DT=" + minDt)));
				String lastDt = (String) p.get("LAST_DAESA_DT");
				int ichang = toInt(p.get("ICHANG_CNT"));
				tasks.add(task("DAESA_ICHANG", "최근 대사 이상", ichang,
						lastDt == null ? "아직 대사를 실행한 기록이 없습니다"
								: "기준일 " + fmt(lastDt)
								  + (ichang > 0 ? " · ⚠ 일치하지 않는 건을 확인하세요" : " · 모두 일치"), ichang > 0,
						"jg01_001_t", lastDt == null ? "" : "JIGEUP_SANGTAE_CD=&DAESA_DT=" + lastDt));
				break;
			}
			default:
				break;
		}
		return tasks;
	}

	/**
	 * 할 일 1건
	 * @param schParam 화면이 열릴 때 조회 조건(dsSch)에 넣을 값 "컬럼=값&컬럼=값" (값이 비면 "전체")
	 */
	private static Map<String, Object> task(String cd, String nm, int cnt, String subText, boolean warn, String pgmId, String schParam) {
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("TASK_CD", cd);
		m.put("TASK_NM", nm);
		m.put("CNT", cnt);
		m.put("SUB_TEXT", cnt == 0 && !"DAESA_ICHANG".equals(cd) ? "처리할 건이 없습니다" : subText);
		m.put("WARN_YN", warn ? "Y" : "N");
		m.put("PGM_ID", pgmId);
		m.put("SCH_PARAM", schParam);
		return m;
	}

	/** yyyyMMdd → yyyy-MM-dd */
	private static String fmt(String ymd) {
		return ymd.substring(0, 4) + "-" + ymd.substring(4, 6) + "-" + ymd.substring(6, 8);
	}

	private static int toInt(Object v) {
		return v == null ? 0 : ((Number) v).intValue();
	}
}
