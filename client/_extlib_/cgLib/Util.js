/**
*  ClaimGate 공통 라이브러리
*  @FileName    Util.js
*  @Creator     강준일
*  @CreateDate  2026.12.11
*  @Desction    값 처리 / 메시지 / 폼 초기화 / 데이터셋 / 프레임 이동
************** 소스 수정 이력 ***************************************************
*  date                 Modifier                Description
*******************************************************************************
*  2026.12.11           강준일                   최초 정의
*  2026.12.12           강준일                   gfnApplyMenuParam (홈 "내 할 일"에서 조회 조건을 넘겨받아 화면 열기)
*******************************************************************************
*/
var pForm = nexacro.Form.prototype;

/************************************************************************************************
 * 값 처리
 ************************************************************************************************/
/**
 * @class null / undefined / 공백 문자열 여부
 * @param {*} val
 * @return {Boolean}
 */
pForm.gfnIsNull = function(val)
{
	if (val === null || val === undefined) return true;
	if (typeof val == "string" && val.trim() == "") return true;
	if (typeof val == "number" && isNaN(val)) return true;
	return false;
};

/**
 * @class null이면 기본값
 * @param {*} val
 * @param {*} [defVal] - 기본값 (생략 시 "")
 * @return {*}
 */
pForm.gfnNvl = function(val, defVal)
{
	if (defVal === undefined) defVal = "";
	return this.gfnIsNull(val) ? defVal : val;
};

/**
 * @class 현재 일자 문자열 (화면 기본값 용도. 업무 판단은 반드시 서버 시간)
 * @param {Number} [nAddDays] - 오늘 기준 더할 일수 (음수 가능)
 * @return {String} YYYYMMDD
 */
pForm.gfnGetDate = function(nAddDays)
{
	var d = new Date();
	if (nAddDays) d.setDate(d.getDate() + nAddDays);
	var pad = function(n) { return (n < 10 ? "0" : "") + n; };
	return "" + d.getFullYear() + pad(d.getMonth() + 1) + pad(d.getDate());
};

/************************************************************************************************
 * 메시지
 ************************************************************************************************/
pForm.gfnAlertMsg = function(sMsg)
{
	this.alert(this.gfnNvl(sMsg, ""));
};

pForm.gfnConfirmMsg = function(sMsg)
{
	return this.confirm(this.gfnNvl(sMsg, ""));
};

/************************************************************************************************
 * 폼
 ************************************************************************************************/
/**
 * @class [필수] 폼 초기화. 모든 화면 onload 첫 줄에서 호출
 * @param {Form} objForm
 */
pForm.gfnFormOnLoad = function(objForm)
{
	objForm.fv_isPopup    = (objForm.opener != null);   // 팝업 여부
	objForm.fv_dsCheckArr = objForm.fv_dsCheckArr || []; // 메뉴 이동·로그아웃 전 미저장 확인 대상
};

/**
 * @class 편집 중인 값을 데이터셋에 반영 (Div 내부까지 재귀) <br>
 * 버튼 클릭 직후 호출 → 입력 중이던 값이 저장에서 빠지는 문제 방지
 * @param {Form} objForm
 */
pForm.gfnUpdateToDatasetAll = function(objForm)
{
	var arrComp = objForm.components;
	for (var i = 0; i < arrComp.length; i++) {
		var objComp = arrComp[i];
		if (typeof objComp.updateToDataset == "function") {
			objComp.updateToDataset();
		}
		if (objComp.form) {
			this.gfnUpdateToDatasetAll(objComp.form);
		}
	}
};

/************************************************************************************************
 * 프레임
 ************************************************************************************************/
/**
 * @class 로그인 화면으로 이동 (세션 만료 / 로그아웃) <br>
 * 전역 정보를 비우고, 열린 팝업을 닫고, 로그인 프레임만 보이게 한다.
 */
pForm.gfnGoLogin = function()
{
	var objApp = nexacro.getApplication();

	var arrPop = nexacro.getPopupFrames();
	for (var i = arrPop.length - 1; i >= 0; i--) {
		try { arrPop[i].form.close(); } catch (e) { trace("팝업 닫기 실패 : " + e); }
	}

	objApp.gdsUserInfo.clearData();
	objApp.gdsMenu.clearData();
	objApp.gvCurMenu   = null;
	objApp.gvMenuParam = null;

	objApp.gvWorkFrame.set_formurl("frame::frameHome.xfdl");
	objApp.gvRootFrameSet.set_separatesize("*,0");

	var objLogin = objApp.gvLoginFrame.form;
	if (objLogin && objLogin.fnReset) objLogin.fnReset();
};

/**
 * @class 홈 "내 할 일"이 넘긴 조회 조건을 검색 데이터셋에 넣는다 (화면의 첫 조회 직전에 호출) <br>
 * 조건은 한 번만 쓰고 비운다 → 같은 화면을 메뉴로 다시 열면 평소 기본 조건으로 열림 <br>
 * 지금 열린 화면(gvCurMenu)과 PGM_ID가 같을 때만 적용, 검색 데이터셋에 없는 컬럼은 무시
 * @param {Dataset} objDs - 검색 데이터셋 (dsSch, 1행)
 * @return {Boolean} 적용했으면 true
 */
pForm.gfnApplyMenuParam = function(objDs)
{
	var objApp = nexacro.getApplication();
	var oParam = objApp.gvMenuParam;
	objApp.gvMenuParam = null;

	var oMenu = objApp.gvCurMenu || {};
	if (!oParam || oParam.PGM_ID != oMenu.PGM_ID || this.gfnIsNull(oParam.PARAM)) return false;

	var arrKv = String(oParam.PARAM).split("&");
	for (var i = 0; i < arrKv.length; i++) {
		var nPos = arrKv[i].indexOf("=");
		if (nPos < 1) continue;
		var sCol = arrKv[i].substr(0, nPos);
		if (objDs.getColumnInfo(sCol) == null) continue;
		objDs.setColumn(0, sCol, arrKv[i].substr(nPos + 1));
	}
	return true;
};

/************************************************************************************************
 * 데이터셋
 ************************************************************************************************/
/**
 * @class 데이터셋 한 행 → 서버 파라미터 문자열 (" COL=값 COL=값")
 * @param {Dataset} objDs
 * @param {Number} nRow
 * @return {String}
 */
pForm.gfn_convDatasetrowToParamstr = function(objDs, nRow)
{
	var sRtn = "";
	for (var i = 0; i < objDs.getColCount(); i++) {
		var sColId = objDs.getColID(i);
		sRtn += " " + sColId + "=" + nexacro.wrapQuote(String(this.gfnNvl(objDs.getColumn(nRow, sColId), "")));
	}
	return sRtn;
};

pForm.gfn_clearDataArr = function(arrDs)
{
	for (var i = 0; i < arrDs.length; i++) arrDs[i].clearData();
};

/**
 * @class 건수 표시 ("총 n건")
 */
pForm.gfn_getDatasetCount = function(objDs, objSta)
{
	if (objSta) objSta.set_text("총 " + objDs.getRowCount() + "건");
};

/**
 * @class 변경 여부 (입력 / 수정 / 삭제)
 * @return {Boolean}
 */
pForm.gfn_isUpdate = function(objDs)
{
	if (objDs.getDeletedRowCount() > 0) return true;
	for (var i = 0; i < objDs.getRowCount(); i++) {
		var nType = objDs.getRowType(i);
		if (nType == Dataset.ROWTYPE_INSERT || nType == Dataset.ROWTYPE_UPDATE) return true;
	}
	return false;
};

/**
 * @class 미저장 변경이 있으면 확인창. 계속 진행해도 되면 true
 * @param {Array} arrDs
 * @return {Boolean}
 */
pForm.gfnConfirmGrdArr = function(arrDs)
{
	for (var i = 0; i < arrDs.length; i++) {
		if (this.gfn_isUpdate(arrDs[i])) {
			return this.gfnConfirmMsg("저장하지 않은 데이터가 있습니다.\n계속하시겠습니까?");
		}
	}
	return true;
};

/************************************************************************************************
 * 사용자
 ************************************************************************************************/
/**
 * @class 로그인 사용자 권한 코드 (CM010: 01 접수담당, 02 손해사정사, 03 심사팀장, 09 관리자) <br>
 * 화면 버튼 제어용. 실제 권한 검증은 서버에서 한다.
 */
pForm.gfnGetGwonhan = function()
{
	return this.gfnNvl(nexacro.getApplication().gdsUserInfo.getColumn(0, "GWONHAN_CD"), "");
};

pForm.gfnGetGwonhanNm = function(sCd)
{
	var oNm = { "01" : "접수담당", "02" : "손해사정사", "03" : "심사팀장", "09" : "관리자" };
	return this.gfnNvl(oNm[sCd], "");
};
