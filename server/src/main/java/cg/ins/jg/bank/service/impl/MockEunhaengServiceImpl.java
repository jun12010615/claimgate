package cg.ins.jg.bank.service.impl;

import java.util.Map;

import javax.annotation.Resource;

import org.slf4j.LoggerFactory;
import org.slf4j.Logger;
import org.egovframe.rte.fdl.cmmn.EgovAbstractServiceImpl;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import cg.cmmn.exception.BizException;
import cg.cmmn.session.SessionUser;
import cg.ins.jg.bank.service.MockEunhaengService;

/**
 * 모의 은행 처리 (시연·테스트용)
 */
@Service("mockEunhaengService")
public class MockEunhaengServiceImpl extends EgovAbstractServiceImpl implements MockEunhaengService {

	private static final Logger LOG = LoggerFactory.getLogger(MockEunhaengServiceImpl.class);

	@Value("${bank.mock.enabled:false}")
	private boolean enabled;

	@Resource(name = "mockEunhaengDAO")
	private MockEunhaengDAO dao;

	@Override
	public int saveCheori(Map<String, Object> param, SessionUser user) {
		if (!enabled) {
			throw new BizException("모의 은행이 꺼져 있습니다. (bank.mock.enabled)");
		}
		if (user == null || !user.hasGwonhan(SessionUser.GWONHAN_ADMIN)) {
			throw new BizException("모의 은행 처리 권한이 없습니다. (관리자만 실행할 수 있습니다)");
		}
		int cnt = dao.insertCheori(param);
		LOG.info("[모의 은행] 처리결과 {}건 적재", cnt);
		return cnt;
	}
}
