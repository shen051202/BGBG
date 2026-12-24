(function fixCainiaoScroll() {
  'use strict';
  if (window.top !== window || location.origin !== 'https://page.cainiao.com' ||
      !/^\/guoguo\/app-myexpress-taobao\/?$/.test(location.pathname)) {
    return {state: 'outside'};
  }
  const wrapper = document.querySelector('#wrapper');
  if (wrapper && wrapper.style.touchAction !== 'none') {
    wrapper.style.touchAction = 'none';
  }
  const pullUp = document.querySelector('.pullUp');
  if (pullUp && !pullUp.dataset.slTap) {
    pullUp.dataset.slTap = '1';
    pullUp.addEventListener('click', function () {
      const vm = document.body && document.body.__vue__;
      if (!vm || vm.completed || typeof vm._pullUpAction !== 'function') return;
      if (/\bloading\b/.test(pullUp.className)) return;
      pullUp.className = 'pullUp loading';
      const label = pullUp.querySelector('.pullUpLabel');
      if (label) label.textContent = '加载中';
      vm._pullUpAction();
    });
  }
  return {state: 'ok'};
})()
