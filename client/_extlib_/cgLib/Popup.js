/**
*  ClaimGate 공통 라이브러리
*  @FileName    Popup.js
*  @Creator     강준일
*  @CreateDate  2026.12.11
*  @Desction    팝업
************** 소스 수정 이력 ***************************************************
*  date                 Modifier                Description
*******************************************************************************
*  2026.12.11           강준일                   최초 정의
*******************************************************************************
*/
var pForm = nexacro.Form.prototype;

/**
 * @class 모달 팝업 열기 <br>
 * oArg의 각 속성은 팝업에서 this.getOwnerFrame().속성명 으로 읽는다. <br>
 * 팝업이 this.close(값)으로 닫히면 콜백(팝업ID, 값) 호출
 * @param {String} sPopId     - 팝업 ID (콜백에서 구분)
 * @param {String} sUrl       - "pop::sajeongsa_p.xfdl"
 * @param {Object} oArg       - { paramDAMDANG_NO : "...", paramCALL_TYPE : "BTN" }
 * @param {String} sCallback  - 보통 "fnPopupCallback"
 * @param {Object} [oOption]  - { titletext, width, height }
 */
pForm.gfnOpenPopup = function(sPopId, sUrl, oArg, sCallback, oOption)
{
	oOption = oOption || {};

	var nWidth  = this.gfnNvl(oOption.width,  600);
	var nHeight = this.gfnNvl(oOption.height, 500);

	var objCf = new ChildFrame();
	objCf.init(sPopId, 0, 0, nWidth, nHeight, null, null, sUrl);
	objCf.set_openalign("center middle");
	objCf.set_showtitlebar(true);
	objCf.set_titletext(this.gfnNvl(oOption.titletext, ""));
	objCf.set_resizable(true);

	objCf.showModal(this.getOwnerFrame(), oArg, this, sCallback);
};
