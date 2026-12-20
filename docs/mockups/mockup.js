/* ==========================================================================
   laterbox 화면 시안 공통 스크립트
   쿼리스트링(state, role) 파싱과 하단 시안 도구의 상태 전환을 처리합니다.
   역할: owner(관리자) / member(승인된 회원) / demo(데모 · 읽기 전용)
   ========================================================================== */

(function () {
  "use strict";

  var VALID_ROLES = ["owner", "member", "demo"];

  // 주소의 쿼리스트링에서 state, role, step, sub 값을 읽는다.
  function readQueryParams(defaultState, defaultRole) {
    var params = new URLSearchParams(window.location.search);
    var state = params.get("state") || defaultState;
    var role = params.get("role") || defaultRole;
    if (VALID_ROLES.indexOf(role) === -1) {
      role = defaultRole;
    }
    var rawStep = parseInt(params.get("step"), 10);
    var step = isNaN(rawStep) ? null : rawStep;
    var sub = params.get("sub") || null;
    return { state: state, role: role, step: step, sub: sub };
  }

  // 현재 state, role, step, sub를 주소창 쿼리스트링에 반영한다(file:// 환경의 예외는 무시).
  function syncQueryParams(state, role, includeRole, step, sub) {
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
      if (state === "tour" && step) {
        url.searchParams.set("step", String(step));
        if (sub) {
          url.searchParams.set("sub", sub);
        } else {
          url.searchParams.delete("sub");
        }
      } else {
        url.searchParams.delete("step");
        url.searchParams.delete("sub");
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
  function updateToolbarButtons(state, role, step) {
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

    var tourBtns = document.querySelectorAll("[data-tour-step]");
    for (var t = 0; t < tourBtns.length; t++) {
      var tBtn = tourBtns[t];
      var isCurrentStep =
        state === "tour" && Number(tBtn.getAttribute("data-tour-step")) === step;
      tBtn.setAttribute("aria-pressed", isCurrentStep ? "true" : "false");
    }
  }

  // 각 시안 페이지가 공통 상태 전환 기능을 초기화한다.
  function initMockup(options) {
    var defaultState = options.defaultState || "default";
    var defaultRole = options.defaultRole || "owner";
    var validStates = options.validStates || [defaultState];
    var includeRole = options.includeRole !== false;
    var defaultTourStep = options.defaultTourStep || 1;
    var onRender = typeof options.onRender === "function" ? options.onRender : function () {};

    // 1. 초기 상태를 쿼리스트링에서 읽고 유효하지 않으면 기본값으로 돌린다.
    var current = readQueryParams(defaultState, defaultRole);
    if (validStates.indexOf(current.state) === -1) {
      current.state = defaultState;
    }
    if (current.state === "tour") {
      current.role = "demo";
      if (!current.step || current.step < 1 || current.step > 8) {
        current.step = defaultTourStep;
      }
    }

    // 2. 상태 적용 함수를 정의한다.
    function apply(nextState, nextRole, shouldSyncUrl, nextStep, nextSub) {
      if (nextState && validStates.indexOf(nextState) !== -1) {
        current.state = nextState;
      }
      if (nextRole && VALID_ROLES.indexOf(nextRole) !== -1) {
        current.role = nextRole;
      }
      if (typeof nextStep === "number" && nextStep >= 1 && nextStep <= 8) {
        current.step = nextStep;
        current.sub = typeof nextSub === "string" && nextSub ? nextSub : null;
      }

      // 투어 상태에서 데모가 아닌 역할로 바꾸면 기본 상태로 돌아간다.
      if (current.state === "tour" && current.role !== "demo") {
        current.state = defaultState;
        current.step = null;
        current.sub = null;
      }
      if (current.state !== "tour") {
        current.step = null;
        current.sub = null;
      } else if (!current.step) {
        current.step = defaultTourStep;
        current.sub = null;
      }

      if (includeRole) {
        applyRoleVisibility(current.role);
      }
      updateToolbarButtons(current.state, current.role, current.step);
      onRender(current.state, current.role, current.step, current.sub);

      if (shouldSyncUrl) {
        syncQueryParams(current.state, current.role, includeRole, current.step, current.sub);
      }
    }

    // 3. 시안 도구 버튼에 클릭 이벤트를 연결한다.
    var stateBtns = document.querySelectorAll("[data-set-state]");
    for (var i = 0; i < stateBtns.length; i++) {
      stateBtns[i].addEventListener("click", function () {
        apply(this.getAttribute("data-set-state"), null, true, null, null);
      });
    }

    var roleBtns = document.querySelectorAll("[data-set-role]");
    for (var j = 0; j < roleBtns.length; j++) {
      roleBtns[j].addEventListener("click", function () {
        apply(null, this.getAttribute("data-set-role"), true, null, null);
      });
    }

    // 4. 첫 화면을 그린다.
    apply(current.state, current.role, false, current.step, current.sub);

    return {
      getState: function () { return current.state; },
      getRole: function () { return current.role; },
      getStep: function () { return current.step; },
      getSub: function () { return current.sub; },
      setState: function (s) { apply(s, null, true, null, null); },
      setRole: function (r) { apply(null, r, true, null, null); },
      setTourStep: function (stepNum, sub) { apply("tour", "demo", true, stepNum, sub || null); }
    };
  }

  /* ==========================================================================
     데모 안내 투어 공통 컨트롤러 (Task 109, 8단계 · 누르기 유도 하위 장면 포함)
     ========================================================================== */

  var TOUR_TOTAL_STEPS = 8;

  var TOUR_STEPS = [
    {
      id: "1",
      step: 1,
      sub: null,
      page: "list",
      targetKey: null,
      interactive: false,
      title: "laterbox는 나중에 읽을 기술 글을 모아 두는 곳입니다",
      desc: "글 주소를 저장해 두면 서버가 본문을 모으고, 집 노트북의 AI가 요약을 붙여 줍니다. 데모 화면을 따라 핵심 기능을 가볍게 둘러보세요.",
      showFlow: true
    },
    {
      id: "2-btn",
      step: 2,
      sub: null,
      page: "list",
      targetKey: "save-btn",
      interactive: true,
      title: "글을 저장할 때는 이 버튼을 누릅니다",
      desc: "위쪽의 \"+ 글 저장\" 버튼을 눌러 보세요. 저장 창이 어떻게 생겼는지 미리 볼 수 있습니다."
    },
    {
      id: "2-modal",
      step: 2,
      sub: "modal",
      page: "list",
      targetKey: "save-url",
      anchorOuterKey: "save-dialog",
      interactive: false,
      title: "여기에 글 주소를 넣고 저장합니다",
      desc: "예시처럼 웹 페이지 주소를 입력하면 수집이 시작됩니다. 데모에서는 저장되지 않으며, 회원은 하루에 정해진 개수까지 저장할 수 있습니다."
    },
    {
      id: "3",
      step: 3,
      sub: null,
      page: "list",
      targetKey: "bookmarklet",
      anchorOuterKey: "save-dialog",
      interactive: false,
      title: "읽던 페이지에서 바로 저장할 수도 있습니다",
      desc: "아래 버튼을 즐겨찾기 막대에 끌어다 두면, 읽던 글에서 한 번 눌러 주소가 채워진 저장 창을 열 수 있습니다. 크롬 확장(개발자 모드)으로도 같은 일을 합니다."
    },
    {
      id: "4",
      step: 4,
      sub: null,
      page: "list",
      targetKey: "article-list",
      interactive: false,
      title: "저장한 글이 여기에 차곡차곡 쌓입니다",
      desc: "제목과 출처, 저장일은 물론 AI가 붙여 준 태그까지 한눈에 볼 수 있습니다."
    },
    {
      id: "5",
      step: 5,
      sub: null,
      page: "list",
      targetKey: "article-status",
      interactive: false,
      title: "처리 과정이 글마다 상태로 보입니다",
      desc: "수집 대기 → 요약 대기 → AI 요약 완료 순서로 바뀝니다. 중간에 실패하면 어떤 이유인지 함께 알려 줍니다."
    },
    {
      id: "6",
      step: 6,
      sub: null,
      page: "list",
      targetKey: "search-and-tags",
      interactive: false,
      title: "검색과 필터로 원하는 글만 골라 봅니다",
      desc: "검색칸에서 제목·출처로 찾고 읽음 상태로 걸러 볼 수 있습니다. 글의 태그를 누르면 그 태그로 거릅니다."
    },
    {
      id: "7-click",
      step: 7,
      sub: "click",
      page: "list",
      targetKey: "sample-article",
      interactive: true,
      pulseInside: true, // 테두리 대신 글 상자 안 제목을 깜박인다(바깥이 어두워 테두리 효과가 보이지 않음)
      title: "예시 글을 눌러 읽기 화면을 열어 보세요",
      desc: "AI 요약이 끝난 글입니다. 이 글을 누르면 요약과 본문이 어떻게 보이는지 확인할 수 있습니다."
    },
    {
      id: "7-summary",
      step: 7,
      sub: null,
      page: "read",
      targetKey: "summary-box",
      interactive: false,
      title: "요약을 먼저 훑어보고 본문으로 내려갑니다",
      desc: "AI가 정리한 3~5문장 요약과 태그가 맨 위에 보입니다. 아래에는 광고와 메뉴를 걷어낸 본문이 이어집니다."
    },
    {
      id: "8",
      step: 8,
      sub: null,
      page: "read",
      targetKey: null,
      interactive: false,
      title: "둘러보기를 마쳤습니다",
      desc: "데모는 읽기 전용이며, 회원가입 후 관리자 승인을 받으면 직접 글을 저장할 수 있습니다. 이 안내는 위쪽 띠의 \"안내 다시 보기\"에서 언제든 다시 열 수 있습니다."
    }
  ];

  // 현재 페이지·단계·하위 상태에 맞는 투어 장면 인덱스를 찾는다.
  function findTourSceneIndex(page, stepNum, sub) {
    if (stepNum === 2) {
      return sub === "modal" ? 2 : 1;
    }
    if (stepNum === 7) {
      if (sub === "click") return 7;
      if (sub === "summary") return 8;
      return page === "read" ? 8 : 7;
    }
    for (var i = 0; i < TOUR_STEPS.length; i++) {
      if (TOUR_STEPS[i].step === stepNum) {
        return i;
      }
    }
    return 0;
  }

  // 데모 안내 투어 UI와 키보드·위치 계산을 초기화한다.
  function createTour(options) {
    var page = options.page; // "list" 또는 "read"
    var getTargetRect = options.getTargetRect; // function(targetKey) -> DOMRect | null
    var getInteractiveElement = typeof options.getInteractiveElement === "function"
      ? options.getInteractiveElement
      : function () { return null; };
    var onGoStep = options.onGoStep; // function(stepNum, sub)
    var onClose = options.onClose; // function()

    var activeIndex = -1;
    var activeStep = null;

    // 1. 투어 오버레이·강조·카드 DOM을 만든다.
    var blocker = document.createElement("div");
    blocker.className = "tour-blocker";
    blocker.hidden = true;

    var backdrop = document.createElement("div");
    backdrop.className = "tour-backdrop";
    backdrop.hidden = true;

    var highlight = document.createElement("div");
    highlight.className = "tour-highlight";
    highlight.hidden = true;

    var card = document.createElement("section");
    card.className = "tour-card";
    card.setAttribute("role", "dialog");
    card.setAttribute("aria-modal", "true");
    card.setAttribute("aria-labelledby", "tour-title");
    card.setAttribute("aria-describedby", "tour-desc");
    card.setAttribute("tabindex", "-1");
    card.hidden = true;

    card.innerHTML =
      '<div class="tour-card-top">' +
      '  <span id="tour-step-badge" class="tour-step-badge">1 / 8</span>' +
      "</div>" +
      '<h2 id="tour-title" class="tour-title"></h2>' +
      '<p id="tour-desc" class="tour-desc"></p>' +
      '<ol id="tour-flow" class="tour-flow" aria-label="처리 흐름" hidden>' +
      '  <li class="tour-flow-step">주소 저장</li>' +
      '  <li class="tour-flow-arrow" aria-hidden="true">→</li>' +
      '  <li class="tour-flow-step">본문 수집</li>' +
      '  <li class="tour-flow-arrow" aria-hidden="true">→</li>' +
      '  <li class="tour-flow-step">AI 요약</li>' +
      '  <li class="tour-flow-arrow" aria-hidden="true">→</li>' +
      '  <li class="tour-flow-step">읽기</li>' +
      "</ol>" +
      '<div class="tour-actions">' +
      '  <button id="tour-skip-btn" type="button" class="btn btn-link">건너뛰기</button>' +
      '  <div class="tour-nav-actions">' +
      '    <button id="tour-prev-btn" type="button" class="btn">이전</button>' +
      '    <button id="tour-next-btn" type="button" class="btn btn-primary">다음</button>' +
      "  </div>" +
      "</div>";

    document.body.appendChild(blocker);
    document.body.appendChild(backdrop);
    document.body.appendChild(highlight);
    document.body.appendChild(card);

    var badgeEl = document.getElementById("tour-step-badge");
    var titleEl = document.getElementById("tour-title");
    var descEl = document.getElementById("tour-desc");
    var flowEl = document.getElementById("tour-flow");
    var skipBtn = document.getElementById("tour-skip-btn");
    var prevBtn = document.getElementById("tour-prev-btn");
    var nextBtn = document.getElementById("tour-next-btn");

    // 2. 강조 테두리와 말풍선 위치를 화면 폭(1440px / 390px)에 맞게 계산한다.
    function positionElements(animate) {
      if (!activeStep) return;

      var isNarrow = window.innerWidth <= 600;
      var targetRect = activeStep.targetKey ? getTargetRect(activeStep.targetKey) : null;

      // 좁은 화면(390px)은 CSS 미디어 쿼리로 아래 고정 카드로 배치한다.
      if (isNarrow) {
        card.classList.remove("tour-card--center");
        card.style.top = "";
        card.style.left = "";
        card.style.right = "";
        card.style.bottom = "";
      }

      if (!targetRect) {
        backdrop.hidden = false;
        highlight.hidden = true;
        highlight.classList.remove("tour-highlight--pulse");
        if (!isNarrow) {
          card.classList.add("tour-card--center");
          card.style.top = "";
          card.style.left = "";
        }
        return;
      }

      var wasHidden = highlight.hidden;
      backdrop.hidden = true;
      highlight.hidden = false;

      // 강조 영역 사각형을 여백 포함해 뷰포트 안에 맞춘다.
      var pad = 6;
      var maxBottom = isNarrow
        ? Math.max(80, window.innerHeight - card.offsetHeight - 24)
        : window.innerHeight - 8;
      var hTop = Math.max(8, targetRect.top - pad);
      var hLeft = Math.max(8, targetRect.left - pad);
      var hRight = Math.min(window.innerWidth - 8, targetRect.right + pad);
      var hBottom = Math.min(maxBottom, targetRect.bottom + pad);
      var hWidth = Math.max(24, hRight - hLeft);
      var hHeight = Math.max(24, hBottom - hTop);

      // 처음 열리거나 스크롤·리사이즈 중에는 위치 이동 전환 없이 바로 맞춘다.
      if (wasHidden || !animate) {
        highlight.classList.add("tour-highlight--instant");
      } else {
        highlight.classList.remove("tour-highlight--instant");
      }

      highlight.style.top = hTop + "px";
      highlight.style.left = hLeft + "px";
      highlight.style.width = hWidth + "px";
      highlight.style.height = hHeight + "px";

      if (wasHidden || !animate) {
        void highlight.offsetWidth;
        highlight.classList.remove("tour-highlight--instant");
      }

      if (isNarrow) {
        return;
      }

      // 넓은 화면(1440px): 말풍선을 강조한 요소 옆(또는 위·아래)에 두고 화면 밖으로 나가지 않게 한다.
      card.classList.remove("tour-card--center");
      var cardRect = card.getBoundingClientRect();
      var cardW = cardRect.width || 360;
      var cardH = cardRect.height || 180;
      var gap = 16;
      var margin = 16;
      var vw = window.innerWidth;
      var vh = window.innerHeight;

      // 저장 창 미리보기(2·3단계)에서는 저장 창 바깥쪽을 기준으로 말풍선을 놓는다.
      var anchorRect = activeStep.anchorOuterKey
        ? getTargetRect(activeStep.anchorOuterKey) || targetRect
        : targetRect;

      var top = margin;
      var left = margin;

      if (vw - (anchorRect.right + gap) >= cardW + margin) {
        // 오른쪽 배치
        left = anchorRect.right + gap;
        top = targetRect.top;
      } else if (anchorRect.left - gap >= cardW + margin) {
        // 왼쪽 배치
        left = anchorRect.left - gap - cardW;
        top = targetRect.top;
      } else if (vh - (hBottom + gap) >= cardH + margin) {
        // 아래쪽 배치
        left = hLeft;
        top = hBottom + gap;
      } else if (hTop - gap >= cardH + margin) {
        // 위쪽 배치
        left = hLeft;
        top = hTop - gap - cardH;
      } else {
        // 공간이 모두 좁으면 오른쪽 아래 안쪽에 안전하게 고정한다.
        left = vw - cardW - margin;
        top = vh - cardH - margin;
      }

      // 뷰포트 안쪽으로 최종 보정한다.
      left = Math.max(margin, Math.min(left, vw - cardW - margin));
      top = Math.max(margin, Math.min(top, vh - cardH - margin));

      card.style.left = Math.round(left) + "px";
      card.style.top = Math.round(top) + "px";
    }

    // 3. 다른 화면에 속한 장면이면 해당 화면으로 이동한다.
    function navigateToScene(sceneIndex) {
      var target = TOUR_STEPS[sceneIndex];
      if (!target) return;
      if (target.page !== page) {
        var dest = target.page === "read" ? "read.html" : "list.html";
        var url = dest + "?role=demo&state=tour&step=" + target.step;
        if (target.sub) {
          url += "&sub=" + encodeURIComponent(target.sub);
        }
        window.location.href = url;
        return;
      }
      onGoStep(target.step, target.sub);
    }

    function navigateStep(stepNum, sub) {
      navigateToScene(findTourSceneIndex(page, stepNum, sub));
    }

    function closeTour() {
      hide();
      onClose();
      var restartBtn = document.getElementById("tour-restart-btn");
      if (restartBtn && !restartBtn.hidden) {
        restartBtn.focus();
      }
    }

    function show(stepNum, sub) {
      var sceneIndex = findTourSceneIndex(page, stepNum, sub);
      var stepObj = TOUR_STEPS[sceneIndex];
      if (!stepObj) return;
      if (stepObj.page !== page) {
        navigateToScene(sceneIndex);
        return;
      }

      var isSceneChanged = !activeStep || activeStep.id !== stepObj.id;
      activeIndex = sceneIndex;
      activeStep = stepObj;

      badgeEl.textContent = stepObj.step + " / " + TOUR_TOTAL_STEPS;
      titleEl.textContent = stepObj.title;
      descEl.textContent = stepObj.desc;
      flowEl.hidden = !stepObj.showFlow;

      prevBtn.hidden = activeIndex <= 0;
      nextBtn.textContent = activeIndex === TOUR_STEPS.length - 1 ? "시작하기" : "다음";
      highlight.classList.toggle("tour-highlight--pulse", Boolean(stepObj.interactive) && !stepObj.pulseInside);

      blocker.hidden = false;
      card.hidden = false;

      // 레이아웃 반영 직후 위치를 계산하고 전환 효과와 포커스를 적용한다.
      window.requestAnimationFrame(function () {
        positionElements(true);
        if (isSceneChanged) {
          card.classList.remove("tour-card--entering");
          void card.offsetWidth;
          card.classList.add("tour-card--entering");
        }
        try {
          card.focus({ preventScroll: true });
        } catch (err) {
          card.focus();
        }
      });
    }

    function hide() {
      activeIndex = -1;
      activeStep = null;
      blocker.hidden = true;
      backdrop.hidden = true;
      highlight.hidden = true;
      highlight.classList.remove("tour-highlight--pulse");
      card.hidden = true;
      card.classList.remove("tour-card--entering");
    }

    // 4. 버튼 및 키보드(Esc, Tab 포커스 순환) 이벤트를 연결한다.
    skipBtn.addEventListener("click", closeTour);

    prevBtn.addEventListener("click", function () {
      if (activeIndex > 0) {
        navigateToScene(activeIndex - 1);
      }
    });

    nextBtn.addEventListener("click", function () {
      if (!activeStep) return;
      if (activeIndex >= TOUR_STEPS.length - 1) {
        // 마지막 "시작하기"는 글 목록(데모)으로 이동한다.
        window.location.href = "list.html?role=demo";
      } else {
        navigateToScene(activeIndex + 1);
      }
    });

    document.addEventListener("keydown", function (event) {
      if (!activeStep) return;

      if (event.key === "Escape") {
        event.preventDefault();
        closeTour();
        return;
      }

      // 누르기 단계의 강조 요소(있으면)와 카드 버튼들로 포커스를 순환시킨다.
      if (event.key === "Tab") {
        var focusables = [];
        if (activeStep.interactive && activeStep.targetKey) {
          var interactiveEl = getInteractiveElement(activeStep.targetKey);
          if (interactiveEl && !interactiveEl.hidden && !interactiveEl.disabled) {
            focusables.push(interactiveEl);
          }
        }
        focusables.push(skipBtn);
        if (!prevBtn.hidden) focusables.push(prevBtn);
        focusables.push(nextBtn);

        event.preventDefault();
        var currentIdx = focusables.indexOf(document.activeElement);
        var nextIdx;
        if (event.shiftKey) {
          nextIdx = currentIdx <= 0 ? focusables.length - 1 : currentIdx - 1;
        } else {
          nextIdx = currentIdx === -1 ? 0 : (currentIdx + 1) % focusables.length;
        }
        focusables[nextIdx].focus();
      }
    });

    function handleViewportChange() {
      positionElements(false);
    }

    window.addEventListener("resize", handleViewportChange);
    window.addEventListener("scroll", handleViewportChange, true);

    // 5. 하단 시안 도구의 "투어 단계: 1 … 8" 버튼과 데모 띠의 "안내 다시 보기" 버튼을 연결한다.
    var tourStepBtns = document.querySelectorAll("[data-tour-step]");
    for (var i = 0; i < tourStepBtns.length; i++) {
      tourStepBtns[i].addEventListener("click", function () {
        var stepNum = Number(this.getAttribute("data-tour-step"));
        navigateStep(stepNum, null);
      });
    }

    var restartBtn = document.getElementById("tour-restart-btn");
    if (restartBtn) {
      restartBtn.addEventListener("click", function () {
        navigateStep(1, null);
      });
    }

    return {
      show: show,
      hide: hide,
      reposition: function () { positionElements(false); },
      isOpen: function () { return activeStep !== null; }
    };
  }

  window.LaterboxMockup = {
    init: initMockup,
    appendRole: appendRoleToHref,
    createTour: createTour
  };
})();
