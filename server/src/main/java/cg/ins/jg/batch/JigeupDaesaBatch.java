package cg.ins.jg.batch;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;

import javax.annotation.Resource;

import org.slf4j.LoggerFactory;
import org.slf4j.Logger;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import cg.cmmn.session.SessionUser;
import cg.ins.jg.bank.service.MockEunhaengService;
import cg.ins.jg.jg01.service.jg01_001_tService;

/**
 * <pre>
 * @title   지급 일일 배치 (은행 전송 · 모의 은행 · 대사)
 * @desc    화면(jg01_001_t)의 버튼과 "같은 서비스"를 호출한다 → 배치용 로직을 따로 두지 않음
 * </pre>
 *
 * 일정 (globals.properties, cron "-" 이면 끔)
 * <pre>
 *  batch.send.cron    매일 16:00  지급대기 → 은행 전송 (은행 마감 전)
 *  batch.mock.cron    매일 16:10  모의 은행 처리결과 적재 (bank.mock.enabled=true 일 때만)
 *  batch.daesa.cron   매일 06:00  "전날" 기준 대사 (은행 결과가 밤사이 다 들어온 뒤)
 * </pre>
 *
 * 실패해도 스케줄러는 계속 돈다 (예외를 잡아 로그만). 같은 기준일 대사는 서비스가 잠금으로 직렬화하고,
 * 재실행해도 결과가 같으므로 실패한 날은 화면에서 기준일을 골라 다시 돌리면 된다.
 *
 * @since   2026. 12. 11.
 */
@Component
public class JigeupDaesaBatch {

	private static final Logger LOG = LoggerFactory.getLogger(JigeupDaesaBatch.class);

	/** 배치 실행 주체 (감사 컬럼·이력의 처리자). 관리자 권한으로 같은 서비스 검증을 통과한다 */
	static final SessionUser BATCH_USER = new SessionUser("BATCH", "일일배치", SessionUser.GWONHAN_ADMIN, null);
	static final String PGM_ID = "jg_batch";

	@Resource(name = "jg01_001_tService")
	private jg01_001_tService jigeupService;

	@Resource(name = "mockEunhaengService")
	private MockEunhaengService mockEunhaengService;

	@Value("${bank.mock.enabled:false}")
	private boolean mockEnabled;

	@Scheduled(cron = "${batch.send.cron:-}")
	public void send() {
		try {
			jigeupService.saveSend(param(), BATCH_USER);
		} catch (RuntimeException e) {
			LOG.error("[배치] 은행 전송 실패", e);
		}
	}

	@Scheduled(cron = "${batch.mock.cron:-}")
	public void mockBank() {
		if (!mockEnabled) {
			return;
		}
		try {
			mockEunhaengService.saveCheori(param(), BATCH_USER);
		} catch (RuntimeException e) {
			LOG.error("[배치] 모의 은행 처리 실패", e);
		}
	}

	@Scheduled(cron = "${batch.daesa.cron:-}")
	public void daesaYesterday() {
		String dt = LocalDate.now().minusDays(1).format(DateTimeFormatter.BASIC_ISO_DATE);
		try {
			Map<String, Object> p = param();
			p.put("DAESA_DT", dt);
			jigeupService.saveDaesa(p, BATCH_USER);
		} catch (RuntimeException e) {
			LOG.error("[배치] 대사 실패 (기준일 {}) → 화면에서 재실행", dt, e);
		}
	}

	/** 웹 요청과 같은 모양의 파라미터 (NxRequest가 넣어 주는 session, PGM_ID를 직접 구성) */
	private static Map<String, Object> param() {
		Map<String, Object> p = new HashMap<>();
		p.put("session", BATCH_USER.toMap());
		p.put("PGM_ID", PGM_ID);
		return p;
	}
}
