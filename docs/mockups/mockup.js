/* ==========================================================================
   laterbox 화면 시안 공통 스크립트
   쿼리스트링(state, role) 파싱과 하단 시안 도구의 상태 전환을 처리합니다.
   ========================================================================== */

(function () {
  "use strict";

  // 주소의 쿼리스트링에서 state와 role 값을 읽는다.
  function readQueryParams(defaultState, defaultRole) {
    var params = new URLSearchParams(window.location.search);
    var state = params.get("state") || defaultState;
    var role = params.get("role") || defaultRole;
    if (role !== "owner" && role !== "demo") {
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

  // 역할(소유자/데모)에 따라 화면 요소와 내부 링크를 갱신한다.
  function applyRoleVisibility(role) {
    var isDemo = role === "demo";

    // 1. 소유자 전용 요소를 숨기거나 표시한다.
    var ownerOnlyEls = document.querySelectorAll("[data-owner-only]");
    for (var i = 0; i < ownerOnlyEls.length; i++) {
      ownerOnlyEls[i].hidden = isDemo;
    }

    // 2. 데모 전용 안내 요소를 표시하거나 숨긴다.
    var demoOnlyEls = document.querySelectorAll("[data-demo-only]");
    for (var j = 0; j < demoOnlyEls.length; j++) {
      demoOnlyEls[j].hidden = !isDemo;
    }

    // 3. 다른 시안 화면으로 이동하는 링크에 role 파라미터를 유지한다.
    var roleLinks = document.querySelectorAll("a[data-preserve-role]");
    for (var k = 0; k < roleLinks.length; k++) {
      var link = roleLinks[k];
      var baseHref = link.getAttribute("data-base-href");
      if (!baseHref) {
        baseHref = link.getAttribute("href");
        link.setAttribute("data-base-href", baseHref);
      }
      if (!baseHref) continue;

      if (isDemo) {
        var sep = baseHref.indexOf("?") === -1 ? "?" : "&";
        link.setAttribute("href", baseHref + sep + "role=demo");
      } else {
        link.setAttribute("href", baseHref);
      }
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
      if (nextRole === "owner" || nextRole === "demo") {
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
    init: initMockup
  };
})();
