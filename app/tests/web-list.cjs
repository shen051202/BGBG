/* Run with Node + Playwright. Offline layout tests. No real account or traffic. */
const {chromium}=require('playwright');
const assert=require('node:assert/strict');
const script=require('fs').readFileSync(require('path').join(__dirname,'../assets/cainiao.js'),'utf8');
const entry="https://page.cainiao.com/guoguo/app-myexpress-taobao/";
const card=(bill,title="书签",state="派送中",extra="")=>'<div class="list-item" '+extra+'>'+
    '<div class="express-info_title">'+title+'</div><div class="express-info_detail">'+
    '<div>快递公司：圆通速递</div><div>快递单号：'+bill+'</div><div>'+state+'</div></div></div>';
const list=(items,name="待收包裹")=>'<div class="express-list"><div class="list-title">'+name+'</div>'+items+'</div>';
(async()=>{
 const browser=await chromium.launch({channel:process.env.BROWSER_CHANNEL||'msedge',headless:true});
 try{
  const page=await browser.newPage({locale:'zh-CN',viewport:{width:375,height:812},isMobile:true});
  await page.route('**/*',r=>r.fulfill({contentType:'text/html; charset=utf-8',body:'<html><body></body></html>'}));
  const check=async markup=>{await page.setContent(markup);return page.evaluate(script);};
  await page.goto('https://example.invalid/');
  assert.equal((await check(list(card('YT123456789012')))).state,'outside');
  await page.goto(entry);
  assert.equal((await check('')).state,'pending');
  assert.equal((await check('<div class="express-list_empty">无</div>')).state,'empty');
  assert.equal((await check(list(card('ZX01234567890'),'已收包裹'))).state,'empty');
  const one=list(card('YT123456789012'));
  const input=one+list(card('SF123456789012','隐藏记录'),'已收包裹')+
    list(card('123456789012345','隐藏商品','已到','style="display:none"'))+
    '<div>快递单号：FAKE123456789</div>';
  const result=await check(input);
  assert.deepEqual(result,{state:'list',rows:[['YT123456789012','圆通速递','书签','派送中']],skipped:0});
  assert.equal((await check(one+'<iframe src="https://login.m.taobao.com/login.htm"></iframe>')).state,'login');
  assert.equal((await check(list(card('YT*****012')+card('{{item.mailNo}}')))).skipped,2);
  assert.equal((await check(list(card('YT11111111111')+card('YT22222222222')))).rows.length,2);
  assert.equal((await check(list(card('YT11111111111').repeat(104)))).skipped,4);
  assert.equal((await check('<div style="display:none">'+one+'</div>')).state,'pending');
  console.log('10 offline browser checks passed');
  const trace=require('fs').readFileSync(require('path').join(__dirname,'../assets/trace.js'),'utf8');
  const run=async html=>{await page.setContent(html);return page.evaluate(trace);};
  const bill='YT123456789012';
  const header='<div class="good-info_number">圆通速递：'+bill+'<img></div>';
  const point=(time,desc)=>'<li class="feed-item"><div class="feed-item_datetime"><div class="feed-item_time">'+time+
      '</div><div class="feed-item_date">2026-12-24</div></div><div class="feed-item_content">'+desc+'</div></li>';
  const row=point('12:30','已到达上海转运中心');
  const older=point('09:01','快件已离开杭州');
  const template='<div class="feed-container"><ul class="feed">'+row+older+'</ul></div>';
  assert.equal((await run(header+template)).state,'outside');
  await page.goto(entry+'express-detail.html?mailNo='+bill);
  assert.equal((await run(template)).state,'pending');
  const traceResult=await run(header+template+'<div class="cp-info_tel">电话：10000</div>');
  assert.deepEqual(traceResult,{state:'trace',bill,rows:[['2026-12-24 12:30','已到达上海转运中心'],['2026-12-24 09:01','快件已离开杭州']]});
  assert.equal((await run(header.replace('good-info_number','cp-info_name')+template)).rows.length,2);
  assert.equal((await run(header.replace(bill,'YT1234567890123')+template)).state,'mismatch');
  assert.equal((await run(header.replace(bill,'YT******9012')+template)).state,'mismatch');
  assert.equal((await run(header+'<div class="feed-empty_text">暂无物流信息</div>')).state,'empty');
  assert.equal((await run(header+'<div style="display:none">'+template+'</div>')).state,'pending');
  assert.equal((await run(header+'<div v-cloak>'+template+'</div>')).state,'pending');
  assert.equal((await run(header+template+'<iframe src="https://login.m.taobao.com/login.htm"></iframe>')).state,'login');
  assert.equal((await run(header+'<ul class="feed">'+row.repeat(50)+'</ul>')).rows.length,40);
  assert.equal((await run(header+'<ul class="feed">'+point('09:00','{{item.standerdDesc}}')+'</ul>')).state,'pending');
  console.log('12 offline detail checks passed');
  const received=require('fs').readFileSync(require('path').join(__dirname,'../assets/received.js'),'utf8');
  const checkRec=async markup=>{await page.setContent(markup);return page.evaluate(received);};
  const recCard=(line1,title="书",route="上海市-杭州市",signed="2026-12-20 14:32",extra="")=>
    '<div class="list-item physical-border" '+extra+'>'+
    '<div class="express-info_header"><div class="express-info_title">'+title+'</div></div>'+
    '<div class="express-info_body litem"><div class="express-info_detail lcont">'+
    '<div>'+line1+'</div><div>'+route+'</div><div>'+(signed?'签收时间：'+signed:'')+'</div>'+
    '</div></div></div>';
  await page.goto('https://example.invalid/');
  assert.equal((await checkRec(list(recCard('中通快递：78901234567890'),'已收包裹'))).state,'outside');
  await page.goto(entry);
  assert.equal((await checkRec(list(card('YT123456789012')))).state,'empty');
  const recReal=list(card('YT123456789012','待收件','派送中'))+
    list(recCard('中通快递：78901234567890','咖啡豆','上海市-杭州市','2026-12-20 14:32')+
      recCard('顺丰速运：SF999999999999','隐藏','北京-上海','2026-12-18 10:00','style="display:none"'),'已收包裹');
  assert.deepEqual(await checkRec(recReal),{
    state:'list',
    rows:[['78901234567890','中通快递','咖啡豆','签收时间 2026-12-20 14:32 · 上海市-杭州市','2026-12-20 14:32']],
    skipped:0,
    more:false,
    loading:false
  });
  const recFallback=list(recCard('运单号：SF123456789012','书','','2026-12-19 09:05'),'已收包裹');
  assert.deepEqual(await checkRec(recFallback),{
    state:'list',
    rows:[['SF123456789012','','书','签收时间 2026-12-19 09:05','2026-12-19 09:05']],
    skipped:0,
    more:false,
    loading:false
  });
  const recBad=list(recCard('中通快递：7890****7890','隐藏单号')+
    recCard("{{item.partnerName||'运单号'}}：{{item.mailNo}}",'模板'),'已收包裹');
  const badRes=await checkRec(recBad);
  assert.equal(badRes.rows.length,0);
  assert.equal(badRes.skipped,2);
  const recLegacy=list(card('SF123456789012','老格式','本人签收'),'已收包裹');
  assert.deepEqual(await checkRec(recLegacy),{
    state:'list',
    rows:[['SF123456789012','圆通速递','老格式','本人签收','']],
    skipped:0,
    more:false,
    loading:false
  });
  assert.equal((await checkRec(recReal+'<iframe src="https://login.m.taobao.com/login.htm"></iframe>')).state,'login');
  assert.equal((await checkRec(list(recCard('中通快递：78901234567890').repeat(103),'已收包裹'))).skipped,3);
  assert.deepEqual(await checkRec(list(card('YT123456789012'))+'<div class="pullUp"><span class="pullUpLabel">上拉加载更多</span></div>'),{
    state:'empty',
    more:true,
    loading:false
  });
  assert.deepEqual(await checkRec(list(card('YT123456789012'))+'<div class="pullUp loading"><span class="pullUpLabel">加载中</span></div>'),{
    state:'empty',
    more:true,
    loading:true
  });
  console.log('10 offline received checks passed');
  const scrollFix=require('fs').readFileSync(require('path').join(__dirname,'../assets/cainiao_scroll.js'),'utf8');
  const loadMoreScript=require('fs').readFileSync(require('path').join(__dirname,'../assets/cainiao_more.js'),'utf8');
  await page.goto('https://example.invalid/');
  await page.setContent('<div id="wrapper"></div><div class="pullUp"><span class="pullUpLabel">上拉加载更多</span></div>');
  assert.equal((await page.evaluate(scrollFix)).state,'outside');
  assert.equal((await page.evaluate(loadMoreScript)).state,'outside');
  await page.goto(entry);
  await page.setContent('<div id="wrapper"></div><div class="pullUp"><span class="pullUpLabel">上拉加载更多</span></div>');
  await page.evaluate(()=>{window.__calls=0;document.body.__vue__={completed:false,currentPage:1,_pullUpAction(){window.__calls++;}};});
  assert.equal((await page.evaluate(scrollFix)).state,'ok');
  assert.equal(await page.evaluate(()=>document.querySelector('#wrapper').style.touchAction),'none');
  await page.click('.pullUp');
  assert.equal(await page.evaluate(()=>window.__calls),1);
  assert.equal(await page.evaluate(()=>document.querySelector('.pullUp').className),'pullUp loading');
  assert.deepEqual(await page.evaluate(loadMoreScript),{state:'busy'});
  await page.evaluate(()=>{document.querySelector('.pullUp').className='pullUp';});
  assert.deepEqual(await page.evaluate(loadMoreScript),{state:'loading',page:1});
  assert.equal(await page.evaluate(()=>window.__calls),2);
  await page.evaluate(()=>{document.body.__vue__.completed=true;});
  assert.deepEqual(await page.evaluate(loadMoreScript),{state:'done'});
  console.log('7 offline pagination checks passed');
 }finally{await browser.close();}
})().catch(e=>{console.error(e);process.exitCode=1;})
