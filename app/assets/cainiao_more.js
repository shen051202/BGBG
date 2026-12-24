(function loadMoreCainiao() {
  'use strict';
  if (window.top !== window || location.origin !== 'https://page.cainiao.com' ||
      !/^\/guoguo\/app-myexpress-taobao\/?$/.test(location.pathname)) {
    return {state: 'outside'};
  }
  function visible(node) {
    return !!node && node.getClientRects().length > 0 && getComputedStyle(node).visibility !== 'hidden';
  }
  if (Array.from(document.querySelectorAll('iframe[src*="login.m.taobao.com"]')).some(visible)) {
    return {state: 'login'};
  }
  const vm = document.body && document.body.__vue__;
  if (!vm || typeof vm._pullUpAction !== 'function') {
    return {state: 'unavailable'};
  }
  if (vm.completed) {
    return {state: 'done'};
  }
  const pullUp = document.querySelector('.pullUp');
  if (pullUp && /\bloading\b/.test(pullUp.className)) {
    return {state: 'busy'};
  }
  if (pullUp) {
    pullUp.className = 'pullUp loading';
    const label = pullUp.querySelector('.pullUpLabel');
    if (label) label.textContent = '加载中';
  }
  vm._pullUpAction();
  return {state: 'loading', page: Number(vm.currentPage) || 1};
})()
