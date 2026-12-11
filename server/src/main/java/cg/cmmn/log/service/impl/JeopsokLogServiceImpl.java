package cg.cmmn.log.service.impl;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import javax.annotation.Resource;

import org.egovframe.rte.fdl.cmmn.EgovAbstractServiceImpl;
import org.springframework.stereotype.Service;

import cg.cmmn.log.service.JeopsokLogService;

/**
 * <pre>
 * @title   개인정보 접속기록 / 로그인 이력
 * @desc    JeopsokLogServiceImpl
 * </pre>
 *
 * insert* 이름이라 AOP 트랜잭션(REQUIRED)이 걸린다.
 * 호출하는 쪽(인터셉터 afterCompletion, 로그인 컨트롤러)에는 열린 트랜잭션이 없으므로 항상 자기 트랜잭션으로 바로 커밋된다
 * → 업무가 롤백돼도, 로그인이 실패해도 기록은 남는다.
 *
 * @since   2026. 12. 12.
 * =================== 변경 내역 ==================
 * 날짜              변경자      내용
 * ------------------------------------------------
 * 2026. 12. 12.     강준일      최초작성
 */
@Service("jeopsokLogService")
public class JeopsokLogServiceImpl extends EgovAbstractServiceImpl implements JeopsokLogService {

	@Resource(name = "jeopsokLogDAO")
	private JeopsokLogDAO dao;

	@Override
	public void insertJeopsokLog(Map<String, Object> map) {
		dao.insertJeopsokLog(map);
	}

	@Override
	public void insertLoginHist(String userNo, String rsltCd, String clientIp, String userAgent) {
		Map<String, Object> m = new HashMap<>();
		m.put("USER_NO", cutBytes(userNo == null || userNo.isBlank() ? "(빈 값)" : userNo.trim(), 20));
		m.put("RSLT_CD", rsltCd);
		m.put("CLIENT_IP", cutBytes(clientIp, 45));
		m.put("USER_AGENT", cutBytes(userAgent, 200));
		dao.insertLoginHist(m);
	}

	@Override
	public Map<String, Object> selectLastLogin(String userNo) {
		return dao.selectLastLogin(userNo);
	}

	/** VARCHAR2는 바이트 기준 → 넘치면 잘라서라도 기록 (기록 실패보다 낫다) */
	public static String cutBytes(String s, int maxBytes) {
		if (s == null) {
			return null;
		}
		if (s.getBytes(StandardCharsets.UTF_8).length <= maxBytes) {
			return s;
		}
		StringBuilder sb = new StringBuilder();
		int bytes = 0;
		for (int i = 0; i < s.length(); ) {
			int cp = s.codePointAt(i);
			int len = new String(Character.toChars(cp)).getBytes(StandardCharsets.UTF_8).length;
			if (bytes + len > maxBytes) {
				break;
			}
			sb.appendCodePoint(cp);
			bytes += len;
			i += Character.charCount(cp);
		}
		return sb.toString();
	}
}
