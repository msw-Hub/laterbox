/* ==========================================================================
   laterbox 화면 시안 공통 스크립트
   쿼리스트링(state, role) 파싱과 하단 시안 도구의 상태 전환을 처리합니다.
   역할: owner(관리자) / member(승인된 회원) / demo(데모 · 읽기 전용)
   ========================================================================== */

(function () {
  "use strict";

  var VALID_ROLES = ["owner", "member", "demo"];

  // 주소의 쿼리스트링에서 state와 role 값을 읽는다.
  function readQueryParams(defaultState, defaultRole) {
    var params = new URLSearchParams(window.location.search);
    var state = params.get("state") || defaultState;
    var role = params.get("role") || defaultRole;
    if (VALID_ROLES.indexOf(role) === -1) {
      role = defaultRole;
    }
    return { state: state, role: role };
  }

  // 현재 state와 role을 주소창 쿼리스트링에 반영한다(file:// 환경의 예외는 무시).
  function syncQueryParams(state, role, includeRole) {
    try {
      var url = new URL(window.location.href);
      if (state) {
        url.searchParams.set("state", state);
      } else {
        url.searchParams.delete("state");
      }
      if (includeRole && role) {
        url.searchParams.set("role", role);
      } else {
        url.searchParams.delete("role");
      }
      window.history.replaceState(null, "", url.toString());
    } catch (err) {
      // 일부 브라우저의 file:// 환경에서는 replaceState가 제한될 수 있으므로 무시한다.
    }
  }

  // 링크 주소에 현재 역할(member, demo)을 붙인다.
  function appendRoleToHref(href, role) {
    if (!href || role === "owner") return href;
    var sep = href.indexOf("?") === -1 ? "?" : "&";
    return href + sep + "role=" + encodeURIComponent(role);
  }

  // 역할(관리자/회원/데모)에 따라 화면 요소와 내부 링크를 갱신한다.
  function applyRoleVisibility(role) {
    var isAdmin = role === "owner";
    var isDemo = role === "demo";

    // 1. 쓰기 가능한 사용자(관리자·회원) 전용 요소를 표시하거나 숨긴다.
    var ownerOnlyEls = document.querySelectorAll("[data-owner-only]");
    for (var i = 0; i < ownerOnlyEls.length; i++) {
      ownerOnlyEls[i].hidden = isDemo;
    }

    // 2. 관리자 전용 요소(회원 관리 링크 등)를 표시하거나 숨긴다.
    var adminOnlyEls = document.querySelectorAll("[data-admin-only]");
    for (var a = 0; a < adminOnlyEls.length; a++) {
      adminOnlyEls[a].hidden = !isAdmin;
    }

    // 3. 데모 전용 안내 요소를 표시하거나 숨긴다.
    var demoOnlyEls = document.querySelectorAll("[data-demo-only]");
    for (var j = 0; j < demoOnlyEls.length; j++) {
      demoOnlyEls[j].hidden = !isDemo;
    }

    // 4. 다른 시안 화면으로 이동하는 링크에 role 파라미터를 유지한다.
    var roleLinks = document.querySelectorAll("a[data-preserve-role]");
    for (var k = 0; k < roleLinks.length; k++) {
      var link = roleLinks[k];
      var baseHref = link.getAttribute("data-base-href");
      if (!baseHref) {
        baseHref = link.getAttribute("href");
        link.setAttribute("data-base-href", baseHref);
      }
      if (!baseHref) continue;

      link.setAttribute("href", appendRoleToHref(baseHref, role));
    }
  }

  // 시안 도구의 버튼 눌림 상태(aria-pressed)를 현재 값에 맞춘다.
  function updateToolbarButtons(state, role) {
    var stateBtns = document.querySelectorAll("[data-set-state]");
    for (var i = 0; i < stateBtns.length; i++) {
      var btn = stateBtns[i];
      var isCurrent = btn.getAttribute("data-set-state") === state;
      btn.setAttribute("aria-pressed", isCurrent ? "true" : "false");
    }

    var roleBtns = document.querySelectorAll("[data-set-role]");
    for (var j = 0; j < roleBtns.length; j++) {
      var rBtn = roleBtns[j];
      var isCurrentRole = rBtn.getAttribute("data-set-role") === role;
      rBtn.setAttribute("aria-pressed", isCurrentRole ? "true" : "false");
    }
  }

  // 각 시안 페이지가 공통 상태 전환 기능을 초기화한다.
  function initMockup(options) {
    var defaultState = options.defaultState || "default";
    var defaultRole = options.defaultRole || "owner";
    var validStates = options.validStates || [defaultState];
    var includeRole = options.includeRole !== false;
    var onRender = typeof options.onRender === "function" ? options.onRender : function () {};

    // 1. 초기 상태를 쿼리스트링에서 읽고 유효하지 않으면 기본값으로 돌린다.
    var current = readQueryParams(defaultState, defaultRole);
    if (validStates.indexOf(current.state) === -1) {
      current.state = defaultState;
    }

    // 2. 상태 적용 함수를 정의한다.
    function apply(nextState, nextRole, shouldSyncUrl) {
      if (nextState && validStates.indexOf(nextState) !== -1) {
        current.state = nextState;
      }
      if (nextRole && VALID_ROLES.indexOf(nextRole) !== -1) {
        current.role = nextRole;
      }

      if (includeRole) {
        applyRoleVisibility(current.role);
      }
      updateToolbarButtons(current.state, current.role);
      onRender(current.state, current.role);

      if (shouldSyncUrl) {
        syncQueryParams(current.state, current.role, includeRole);
      }
    }

    // 3. 시안 도구 버튼에 클릭 이벤트를 연결한다.
    var stateBtns = document.querySelectorAll("[data-set-state]");
    for (var i = 0; i < stateBtns.length; i++) {
      stateBtns[i].addEventListener("click", function () {
        apply(this.getAttribute("data-set-state"), null, true);
      });
    }

    var roleBtns = document.querySelectorAll("[data-set-role]");
    for (var j = 0; j < roleBtns.length; j++) {
      roleBtns[j].addEventListener("click", function () {
        apply(null, this.getAttribute("data-set-role"), true);
      });
    }

    // 4. 첫 화면을 그린다.
    apply(current.state, current.role, false);

    return {
      getState: function () { return current.state; },
      getRole: function () { return current.role; },
      setState: function (s) { apply(s, null, true); },
      setRole: function (r) { apply(null, r, true); }
    };
  }

  window.LaterboxMockup = {
    init: initMockup,
    appendRole: appendRoleToHref
  };
})();
