/* V2 新增页面逻辑 */
'use strict';

// ========== 14 态任务状态机 SM-1 ==========
const SM1_STATES = [
  {key:'DRAFT',label:'草稿'},{key:'CONFIGURING',label:'配置中'},{key:'PENDING_REVIEW',label:'待审核'},
  {key:'REJECTED',label:'已驳回'},{key:'APPROVED',label:'已通过'},{key:'PUBLISHED',label:'已发布'},
  {key:'DISPATCHING',label:'分发中'},{key:'DISPATCH_FAILED',label:'分发失败'},{key:'EXECUTING',label:'执行中'},
  {key:'PAUSED',label:'已暂停'},{key:'COMPLETED',label:'已完成'},{key:'COLLECTING',label:'回收中'},
  {key:'FAILED',label:'失败'},{key:'ARCHIVED',label:'已归档'},{key:'CANCELLED',label:'已取消'},
];
const SM1_TAG = {
  '草稿':'tag-draft','配置中':'tag-draft','待审核':'tag-pending','已驳回':'tag-fail',
  '已通过':'tag-pending','已发布':'tag-done','分发中':'tag-running','分发失败':'tag-fail',
  '执行中':'tag-running','已暂停':'tag-pending','已完成':'tag-done','回收中':'tag-running',
  '失败':'tag-fail','已归档':'tag-done','已取消':'tag-offline',
};

// ========== SM-2 终端 8 态状态机 ==========
const SM2_STATES = [
  {key:'REGISTERED',label:'已注册'},{key:'ONLINE',label:'在线'},{key:'OFFLINE',label:'离线'},
  {key:'UPDATING',label:'升级中'},{key:'BUSY',label:'执行中'},{key:'FAULT',label:'故障'},
  {key:'RETIRED',label:'已注销'},
];
const SM2_TAG = {
  REGISTERED:'tag-draft',ONLINE:'tag-online',OFFLINE:'tag-offline',UPDATING:'tag-pending',
  BUSY:'tag-running',FAULT:'tag-fail',RETIRED:'tag-offline',
};
function sm2Label(key){ return (SM2_STATES.find(s=>s.key===key)||{}).label||key; }
function sm2Idx(key){ return SM2_STATES.findIndex(s=>s.key===key); }
function isDevConnected(smState){ return ['ONLINE','BUSY','UPDATING','FAULT'].includes(smState); }

// ========== SM-4 生产 8 态状态机 ==========
const SM4_STATES = [
  {key:'PENDING',label:'待触发'},{key:'QUEUED',label:'排队中'},{key:'SCHEDULED',label:'已调度'},
  {key:'RUNNING',label:'处理中'},{key:'SUCCEEDED',label:'成功'},{key:'FAILED',label:'失败'},
  {key:'RETRYING',label:'重试中'},{key:'ABORTED',label:'已终止'},
];
const SM4_TAG = {
  PENDING:'tag-draft',QUEUED:'tag-draft',SCHEDULED:'tag-pending',RUNNING:'tag-running',
  SUCCEEDED:'tag-done',FAILED:'tag-fail',RETRYING:'tag-pending',ABORTED:'tag-offline',
};
function sm4Label(key){ return (SM4_STATES.find(s=>s.key===key)||{}).label||key; }
function sm4Idx(key){ return SM4_STATES.findIndex(s=>s.key===key); }

// ========== 项目级数据隔离 ==========
const PROJECTS = [
  {id:'proj-east',name:'华东试验场',desc:'121.43–121.51°E, 31.19–31.27°N'},
  {id:'proj-nw',name:'西北管廊区',desc:'西北管廊试验段'},
  {id:'proj-demo',name:'演示项目',desc:'内部演示与培训'},
];
function switchProject(projectId){
  const p=PROJECTS.find(x=>x.id===projectId);
  if(!p||state.projectId===projectId) return;
  state.projectId=projectId;
  state.selectedTask=null; state.selectedGis=0; state.selectedGisId=null; state.selectedMag=0;
  const geoDefault=projectId==='proj-nw'?'ea-nw-pipe':projectId==='proj-demo'?'ea-demo-1':'ea-east-a';
  state.selectedExpAreaId=geoDefault;
  state.selectedGeoNodeId=geoDefault;
  $('projectSwitcher').value=projectId;
  renderDashboard(); renderTasks(); renderDevices(); renderDevDetail();
  renderGisTree(); renderProduction(); renderMagTable(); renderAlerts();
  renderDataResults(); buildNav();
  if(state.view==='monitor'){ renderMonitorDevs(); drawMap?.('monitorMap',{trajectory:true,devices:true,animate:true}); }
  if(state.view==='dashboard'&&typeof drawDashboardMap==='function') drawDashboardMap();
  if(state.view==='gis'){ if(typeof syncGisViewMode==='function') syncGisViewMode(); else drawMap?.('gisMap',{editable:true}); }
  if(state.view==='magmap') drawMap?.('coverageMap',{coverage:true});
  toast('已切换项目：'+p.name+'（数据已隔离）');
  addAudit('切换项目',ROLES[state.roleIdx].name,p.name);
}
function filterByProject(list, key='projectId'){
  if(!state.projectId) return list;
  return list.filter(item=>item[key]===state.projectId);
}

// ========== FR-10.9 业务报表导出 ==========
function exportReport(type){
  const proj=PROJECTS.find(p=>p.id===state.projectId)?.name||'全部';
  const ts=new Date().toISOString().slice(0,10);
  let rows=[], filename='';
  if(type==='tasks'){
    rows=filterByProject(TASKS).map(t=>[t.id,t.type,t.name,smLabel(t.smState),t.dev,t.progress+'%',t.time,t.region]);
    filename=`任务报表_${proj}_${ts}.csv`;
  } else if(type==='production'){
    rows=filterByProject(PROD_QUEUE).map(p=>[p.id,p.src,p.pri,p.node,p.progress+'%',sm4Label(p.smState),p.time||'—']);
    filename=`生产报表_${proj}_${ts}.csv`;
  } else if(type==='alarms'){
    rows=filterByProject(ALERTS).filter(a=>!a.resolved).map(a=>[a.id,a.level,a.time,a.msg,a.dev]);
    filename=`告警报表_${proj}_${ts}.csv`;
  }
  const header={tasks:['任务编号','类型','名称','状态','终端','进度','创建时间','区域'],
    production:['任务ID','来源','优先级','算力节点','进度','状态','时间'],
    alarms:['告警ID','级别','时间','内容','设备']}[type];
  const csv=[header,...rows].map(r=>r.join(',')).join('\n');
  const blob=new Blob(['\ufeff'+csv],{type:'text/csv;charset=utf-8'});
  const a=document.createElement('a');
  a.href=URL.createObjectURL(blob); a.download=filename; a.click();
  toast(`${filename} 已导出（${rows.length} 条）`);
  addAudit('报表导出',ROLES[state.roleIdx].name,filename,`${type} · ${rows.length} 条`);
}

// ========== 审计日志 · 哈希链 (SEC-V1) ==========
const AUDIT_GENESIS = '0000000000000000000000000000000000000000000000000000000000000000';

function computeAuditHash(entry, prevHash){
  const payload=[entry.time,entry.user,entry.action,entry.resource,entry.detail||'',entry.ip||'',prevHash||AUDIT_GENESIS].join('|');
  let h=5381;
  for(let i=0;i<payload.length;i++) h=((h<<5)+h)^payload.charCodeAt(i);
  const hex=Math.abs(h).toString(16).padStart(8,'0');
  return ('0000000000000000000000000000000000000000000000000000000000000000'+hex).slice(-64);
}

function rebuildAuditChain(logs){
  let prev=AUDIT_GENESIS;
  (logs||[]).slice().reverse().forEach(entry=>{
    entry.prev_hash=prev;
    entry.hash=computeAuditHash(entry,prev);
    prev=entry.hash;
  });
}

function verifyAuditChain(logs){
  let prev=AUDIT_GENESIS;
  let broken=-1;
  const chrono=(logs||[]).slice().reverse();
  chrono.forEach((entry,i)=>{
    if(broken>=0) return;
    if(entry.prev_hash!==prev){ broken=chrono.length-1-i; return; }
    const expect=computeAuditHash(entry,prev);
    if(entry.hash!==expect) broken=chrono.length-1-i;
    prev=entry.hash;
  });
  return broken;
}

function _magApiMode(){
  if(typeof MagApi!=='undefined'&&MagApi.shouldUseBackend&&MagApi.shouldUseBackend()) return true;
  return !!(window.__MAG_VUE_HOST__||window.__MAG_EMBED__);
}

const _MOCK_AUDIT_LOGS = [
  {time:'2026-09-08 09:00:12',user:'zhanggui',action:'创建任务',resource:'MAP-2026-0312',ip:'10.0.1.50',detail:'建图任务草稿'},
  {time:'2026-09-08 09:15:33',user:'lishen',action:'审核通过',resource:'MAP-2026-0308',ip:'10.0.1.51',detail:'参数冻结解除'},
  {time:'2026-09-08 08:45:00',user:'admin',action:'修改权限',resource:'角色:运维工程师',ip:'10.0.1.10',detail:'新增运维模块权限'},
  {time:'2026-09-08 10:20:00',user:'zhanggui',action:'任务发布',resource:'MAP-2026-0308',ip:'10.0.1.50',detail:'发布至终端可见'},
  {time:'2026-09-08 10:25:15',user:'system',action:'终端分发',resource:'UAV-001',ip:'—',detail:'MQTT cmd/task ACK'},
  {time:'2026-09-08 11:00:00',user:'wangfei',action:'OTA升级',resource:'UAV-003',ip:'10.0.1.52',detail:'FW-1.9.0 签名验签通过'},
  {time:'2026-09-08 07:30:00',user:'zhaoalgo',action:'磁图发布',resource:'MAG-v2.3',ip:'10.0.1.53',detail:'灰度 20% 终端'},
];
let AUDIT_LOGS = _magApiMode() ? [] : _MOCK_AUDIT_LOGS.slice();
if (!_magApiMode()) rebuildAuditChain(AUDIT_LOGS);

// ========== 网关连接 ==========
const _MOCK_GW_CONNECTIONS = [
  {sn:'UAV-001',smState:'BUSY',proto:'MQTT/TLS',session:'S-8821',rate:'2.4 MB/s',cache:'—'},
  {sn:'UAV-003',smState:'BUSY',proto:'MQTT/TLS',session:'S-8823',rate:'1.8 MB/s',cache:'128 MB'},
  {sn:'UAV-005',smState:'ONLINE',proto:'MQTT/TLS',session:'S-8825',rate:'0.5 MB/s',cache:'—'},
  {sn:'UAV-007',smState:'OFFLINE',proto:'—',session:'—',rate:'—',cache:'256 MB'},
  {sn:'UAV-009',smState:'ONLINE',proto:'MQTT/TLS',session:'S-8829',rate:'3.1 MB/s',cache:'—'},
  {sn:'UAV-010',smState:'UPDATING',proto:'MQTT/TLS',session:'S-8830',rate:'0.1 MB/s',cache:'—'},
  {sn:'UAV-011',smState:'FAULT',proto:'MQTT/TLS',session:'S-8831',rate:'—',cache:'64 MB'},
];
let GW_CONNECTIONS = _magApiMode() ? [] : _MOCK_GW_CONNECTIONS.slice();
const _MOCK_GW_TRANSFERS = [
  {id:'T-001',dev:'UAV-003',task:'GNSS-0015',type:'断点续传',progress:67,chunks:'134/200',status:'传输中'},
  {id:'T-002',dev:'UAV-007',task:'MAP-0298',type:'离线补传',progress:0,chunks:'0/180',status:'等待网络'},
];
let GW_TRANSFERS = _magApiMode() ? [] : _MOCK_GW_TRANSFERS.slice();

// ========== 设备证书 ==========
const _MOCK_DEV_CERTS = [
  {dev:'UAV-001',sn:'CERT-001',issue:'2026-03-01',expire:'2027-03-01',status:'有效'},
  {dev:'UAV-003',sn:'CERT-003',issue:'2026-01-15',expire:'2027-01-15',status:'有效'},
  {dev:'UAV-005',sn:'CERT-005',issue:'2026-06-01',expire:'2027-06-01',status:'有效'},
  {dev:'UAV-007',sn:'CERT-007',issue:'2025-12-01',expire:'2026-12-01',status:'即将过期'},
  {dev:'UAV-009',sn:'CERT-009',issue:'2026-03-01',expire:'2027-03-01',status:'有效'},
];
let DEV_CERTS = _magApiMode() ? [] : _MOCK_DEV_CERTS.slice();
const _MOCK_DEV_GROUPS = [
  {name:'华东试验场-A组',members:['UAV-001','UAV-005'],desc:'建图主力'},
  {name:'GNSS测试组',members:['UAV-003'],desc:'拒止导航测试'},
  {name:'待升级组',members:['UAV-007','UAV-009'],desc:'固件 v1.8.0 以下'},
];
let DEV_GROUPS = _magApiMode() ? [] : _MOCK_DEV_GROUPS.slice();

// ========== 磁图版本历史 ==========
const MAG_HISTORY = [
  {ver:'v2.3',date:'2026-09-01',change:'A区完整覆盖，漂移修正 DRIFT-Q3',status:'当前生效',task:'MAP-0301'},
  {ver:'v2.2',date:'2026-08-15',change:'B区补测增量更新',status:'已作废',task:'MAP-0290'},
  {ver:'v2.1',date:'2026-07-01',change:'初版发布',status:'已归档',task:'MAP-0280'},
  {ver:'v1.8',date:'2026-05-10',change:'西北管廊区首版',status:'已过期',task:'MAP-0250'},
];

// ========== 回放事件 ==========
const REPLAY_EVENTS = [
  {pos:0.15,label:'起飞',type:'info'},{pos:0.35,label:'进入禁飞区边缘',type:'warn'},
  {pos:0.52,label:'弱网缓存',type:'warn'},{pos:0.68,label:'PL>阈值 · nav degraded',type:'fail'},
  {pos:0.72,label:'匹配得分下降',type:'warn'},{pos:0.85,label:'续传完成',type:'info'},
];

// ========== 登录 ==========
function initLogin(){
  const overlay=$('loginOverlay');
  if(window.__MAG_EMBED__&&typeof MagApi!=='undefined'&&MagApi.hasToken()){
    overlay.style.display='none';
    if(typeof setRoleByIndex==='function') setRoleByIndex(4);
    return;
  }
  overlay.style.display='flex';
  $('loginBtn').addEventListener('click',()=>{
    state.roleIdx=+($('loginRole')?.value||0);
    const r=ROLES[state.roleIdx];
    $('userName').textContent=r.name;
    $('userRole').textContent=r.role;
    $('userAvatar').textContent=r.avatar;
    overlay.style.display='none';
    buildNav(); updateHeaderBtn(); renderTasks();
    toast('欢迎，'+r.name+'（'+r.role+'）');
    addAudit('登录系统',r.name,'会话建立');
    $('guideOverlay').style.display='flex';
  });
}

// ========== 工作台磁图覆盖摘要（右侧统计，地图层见 dashMap）==========
function renderDashCovStats(){
  const el=$('dashCovStats'); if(!el) return;
  const mags=filterByProject(MAG_PRODUCTS);
  const current=mags.filter(m=>m.sm3State==='CURRENT').length;
  const deprecated=mags.filter(m=>m.sm3State==='DEPRECATED').length;
  const cur=mags.find(m=>m.sm3State==='CURRENT')||mags[0];
  const cov=typeof getCoverageForMag==='function'&&cur?getCoverageForMag(cur.id):null;
  const uncovered=cov?cov.cells.filter(c=>!c.covered).length:0;
  const proj=PROJECTS.find(p=>p.id===state.projectId);
  el.innerHTML=`
    <div class="stat-row"><span class="k">当前项目</span><span style="color:var(--accent)">${proj?.name||'—'}</span></div>
    <div class="stat-row"><span class="k">生效产品 (SM-3)</span><span style="color:var(--green)">${current}</span></div>
    <div class="stat-row"><span class="k">已失效</span><span style="color:var(--red)">${deprecated}</span></div>
    <div class="stat-row"><span class="k">当前层</span><span>${cur?cur.ver+' · '+cur.alt:'—'}</span></div>
    <div class="stat-row"><span class="k">覆盖率</span><span style="color:var(--green)">${cov?(cov.ratio*100).toFixed(1)+'%':'—'}</span></div>
    <div class="stat-row"><span class="k">未覆盖格</span><span style="color:var(--yellow)">${uncovered} 格</span></div>
    <button type="button" class="btn btn-sm btn-primary" style="width:100%;margin-top:8px" onclick="switchView('magmap')">查看磁图产品库</button>`;
}
window.renderDashCovStats=renderDashCovStats;

// ========== 数据曲线页 ==========
function renderCurves(){
  drawCurveCharts();
}
function drawCurveCharts(){
  const bc=window.BACKEND_CURVES;
  if(bc&&bc.mag&&bc.mag.length){
    const mag=[
      bc.mag.map(r=>Number(r.magX||r.mag_x||0)),
      bc.mag.map(r=>Number(r.magY||r.mag_y||0)),
      bc.mag.map(r=>Number(r.magZ||r.mag_z||0))
    ];
    const imu=bc.imu&&bc.imu.length?[
      bc.imu.map(r=>Number(r.accelX||r.accel_x||0)),
      bc.imu.map(r=>Number(r.accelY||r.accel_y||0))
    ]:null;
    const gnss=bc.gnss&&bc.gnss.length?[
      bc.gnss.map(r=>Number(r.gnssLat||r.gnss_lat||0)),
      bc.gnss.map(r=>Number(r.gnssFix!=null?r.gnssFix:(r.gnss_fix!=null?r.gnss_fix:0)))
    ]:null;
    drawLineChart('curveMag',mag,['#bc8cff','#58a6ff','#3fb950']);
    if(imu) drawLineChart('curveImu',imu,['#f0883e','#d29922']);
    if(gnss) drawLineChart('curveGnss',gnss,['#3fb950','#58a6ff']);
    return;
  }
  const n=150;
  const mag=[Array.from({length:n},(_,i)=>0.5+Math.sin(i*.06)*.25),Array.from({length:n},(_,i)=>0.4+Math.cos(i*.05)*.2),Array.from({length:n},(_,i)=>0.55+Math.sin(i*.04)*.15)];
  const imu=[Array.from({length:n},(_,i)=>0.5+Math.random()*.1),Array.from({length:n},(_,i)=>0.3+Math.sin(i*.08)*.15)];
  const gnss=[Array.from({length:n},(_,i)=>0.7-Math.abs(Math.sin(i*.03))*.3),Array.from({length:n},(_,i)=>0.4+Math.random()*.2)];
  drawLineChart('curveMag',mag,['#bc8cff','#58a6ff','#3fb950']);
  drawLineChart('curveImu',imu,['#f0883e','#d29922']);
  drawLineChart('curveGnss',gnss,['#3fb950','#58a6ff']);
}

// ========== 通信网关 ==========
function renderGateway(){
  const live=typeof window.GW_LIVE_SUMMARY!=='undefined'&&window.GW_LIVE_SUMMARY?window.GW_LIVE_SUMMARY:null;
  const online=live&&live.onlineConnections!=null?live.onlineConnections:GW_CONNECTIONS.filter(c=>isDevConnected(c.smState)).length;
  const totalConn=live&&live.totalConnections!=null?live.totalConnections:GW_CONNECTIONS.length;
  const transferring=live&&live.transferringJobs!=null?live.transferringJobs:GW_TRANSFERS.filter(t=>t.status==='传输中').length;
  const gm=live&&live.gatewayMetrics?live.gatewayMetrics:{};
  const throughput=gm.latestCacheWrites!=null?String(gm.latestCacheWrites):((gm.platformForward&&gm.platformForward.sent)!=null?String(gm.platformForward.sent):'—');
  const wsSub=gm.wsSubscribers!=null?gm.wsSubscribers:'—';
  $('gwKpi').innerHTML=`
    <div class="kpi"><div class="label">在线连接</div><div class="value green">${online}</div><div class="sub">共 ${totalConn} 注册</div></div>
    <div class="kpi"><div class="label">网关转发</div><div class="value accent">${throughput}</div><div class="sub">ingest 累计 / 缓存写</div></div>
    <div class="kpi"><div class="label">续传任务</div><div class="value yellow">${transferring}</div></div>
    <div class="kpi"><div class="label">WS 订阅</div><div class="value ${gm.reachable===false?'red':'green'}">${wsSub}</div><div class="sub">${gm.reachable===false?'网关不可达':'实时订阅'}</div></div>`;
  $('gwConnTable').innerHTML=GW_CONNECTIONS.map(c=>`<tr>
    <td style="font-family:Consolas">${c.sn}</td>
    <td><span class="tag ${SM2_TAG[c.smState]||'tag-offline'}">${sm2Label(c.smState)}</span></td>
    <td>${c.proto}</td><td>${c.session}</td><td>${c.rate}</td><td>${c.cache}</td></tr>`).join('');
  $('gwTransfer').innerHTML=GW_TRANSFERS.map(t=>`<div style="margin-bottom:12px;padding:10px;background:var(--bg);border-radius:6px;border:1px solid var(--border)">
    <div class="stat-row"><span class="k">${t.dev} · ${t.task}</span><span class="tag ${t.status==='传输中'?'tag-running':'tag-pending'}">${t.status}</span></div>
    <div class="stat-row"><span class="k">类型</span><span>${t.type}</span></div>
    <div class="stat-row"><span class="k">分片</span><span>${t.chunks}</span></div>
    <div class="progress-bar" style="margin-top:6px"><div class="progress-fill accent" style="width:${t.progress}%"></div></div>
    <div style="font-size:10px;color:var(--muted);margin-top:4px">${t.progress}% · 校验 SHA256 OK</div>
  </div>`).join('');
}
function startGwStream(){
  if(timers.gwStream) return;
  const el=$('gwMsgStream'); if(!el) return;
  if(typeof MagLive!=='undefined'&&MagLive.startGatewayLive&&MagLive.startGatewayLive()){
    if(typeof MagLive.loadGatewaySummaryForRender==='function'){
      MagLive.loadGatewaySummaryForRender().then(function(){ renderGateway(); });
    }
    return;
  }
  const topics=['telemetry/mag','telemetry/imu','telemetry/nav','event/calib','status','ack','cmd/task','cmd/calib'];
  timers.gwStream=setInterval(()=>{
    if(state.view!=='gateway') return;
    const t=new Date().toTimeString().slice(0,8);
    const sn=['UAV-001','UAV-003','UAV-005'][Math.floor(Math.random()*3)];
    const topic=topics[Math.floor(Math.random()*topics.length)];
    const div=document.createElement('div');
    div.style.cssText='padding:2px 0;border-bottom:1px dashed #21262d';
    div.innerHTML=`<span style="color:var(--muted)">${t}</span> <span style="color:var(--accent)">v1/${sn}/${topic}</span> QoS1`;
    el.prepend(div);
    if(el.children.length>40) el.lastChild.remove();
  },600);
}
function stopGwStream(){
  if(typeof MagLive!=='undefined'&&MagLive.stopGatewayLive) MagLive.stopGatewayLive();
  clearInterval(timers.gwStream); timers.gwStream=null;
}
function simResume(){
  const t=GW_TRANSFERS.find(x=>x.status==='等待网络');
  if(t){ t.status='传输中'; t.progress=12; toast('网络恢复，开始离线补传'); renderGateway(); }
  else toast('无等待中的补传任务','warn');
}

// ========== 接口管理 ==========
function renderApi(tab='rest'){
  const el=$('apiContent');
  if(tab==='grpc'&&typeof renderGrpcApi==='function'){ renderGrpcApi(el); return; }
  if(tab==='mqtt-endpoint'&&typeof renderMqttEndpoint==='function'){ renderMqttEndpoint(el); return; }
  const eps=(typeof API_ENDPOINTS!=='undefined'&&API_ENDPOINTS.length)?API_ENDPOINTS:[];
  if(tab==='rest') {
    const rest=eps.filter(e=>(e.ep_type||e.epType)==='rest');
    const rows=rest.length?rest.map(a=>[a.method||'GET',a.proto||a.remark||'—',a.remark||a.service_name||'—']):[['GET','/api/v1/spatial-objects','空间对象 CRUD'],['POST','/api/v1/missions','创建任务']];
    el.innerHTML=`<div class="panel-body no-pad"><table><thead><tr><th>方法</th><th>路径</th><th>说明</th><th>操作</th></tr></thead><tbody>
    ${rows.map(a=>`<tr><td><span class="tag tag-${a[0]==='GET'?'online':'pending'}">${a[0]}</span></td><td style="font-family:Consolas;font-size:11px">${a[1]}</td><td>${a[2]}</td><td><button class="btn btn-sm" data-try="${a[1]}">试调</button></td></tr>`).join('')}
  </tbody></table></div>`;
  }
  else if(tab==='mqtt') el.innerHTML=`<div class="panel-body no-pad"><table><thead><tr><th>方向</th><th>主题</th><th>说明</th><th>QoS</th></tr></thead><tbody>
    ${[['↑','v1/{sn}/telemetry/mag','地磁遥测','1'],['↑','v1/{sn}/telemetry/imu','IMU','1'],['↑','v1/{sn}/telemetry/gnss','GNSS','1'],['↑','v1/{sn}/telemetry/nav','导航解算 PL/匹配','1'],['↑','v1/{sn}/event/calib','标定阶段事件','1'],['↑','v1/{sn}/data/image','图像块','1'],['↑','v1/{sn}/status','心跳','1'],['↑','v1/{sn}/ack','指令确认','1'],['↓','v1/{sn}/cmd/task','任务下发','1'],['↓','v1/{sn}/cmd/calib','标定控制 start/spin','1'],['↓','v1/{sn}/cmd/config','参数/ magCalib','1'],['↓','v1/{sn}/cmd/ota','OTA','1'],['↓','v1/{sn}/cmd/control','暂停/恢复/取消','1'],['↓','v1/system/notify','平台广播','1']].map(m=>`<tr><td>${m[0]}</td><td style="font-family:Consolas;font-size:11px;color:var(--accent)">${m[1]}</td><td>${m[2]}</td><td>${m[3]}</td></tr>`).join('')}
  </tbody></table></div>`;
  else el.innerHTML=`<div class="panel-body no-pad"><table><thead><tr><th>编号</th><th>事件</th><th>生产者</th><th>消费者</th></tr></thead><tbody>
    ${[['EV-1','mission.created','业务服务','网关/调度'],['EV-2','mission.reviewed','业务服务','审计'],['EV-3','mission.published','业务服务','网关'],['EV-4','mission.dispatched','网关','终端'],['EV-5','device.offline/online','网关','业务/监控'],['EV-6','data.batch.ready','存储','生产调度'],['EV-7','prod.job.finished','生产调度','业务/告警'],['EV-8','magmap.released','生产调度','网关/终端'],['EV-9','alarm.raised','各模块','告警中心'],['EV-10','audit.recorded','各模块','审计存储']].map(e=>`<tr><td>${e[0]}</td><td style="font-family:Consolas;color:var(--mag)">${e[1]}</td><td>${e[2]}</td><td>${e[3]}</td></tr>`).join('')}
  </tbody></table></div>`;
  el.querySelectorAll('[data-try]')?.forEach(b=>b.addEventListener('click',()=>toast('试调 '+b.dataset.try+' → 200 OK')));
}

// ========== 审计中心 ==========
function renderAudit(filter={}){
  let list=AUDIT_LOGS.slice();
  if(filter.user) list=list.filter(a=>a.user.includes(filter.user));
  if(filter.action) list=list.filter(a=>a.action===filter.action);
  const broken=verifyAuditChain(list);
  const chainOk=broken<0;
  const banner=`<div class="audit-chain-banner ${chainOk?'ok':'fail'}">
    <span>哈希链完整性：${chainOk?'✓ 未检测到篡改':'✗ 链断裂于第 '+(list.length-broken)+' 条'}</span>
    <button class="btn btn-sm" id="auditVerifyBtn">重新验链</button>
    <button class="btn btn-sm" id="auditTamperDemo" title="演示篡改检测">模拟篡改</button>
  </div>`;
  $('auditTable').innerHTML=banner+`<table><thead><tr><th>时间</th><th>操作人</th><th>操作</th><th>对象</th><th>prev_hash</th><th>hash</th><th>详情</th></tr></thead><tbody>
    ${list.map(a=>`<tr><td>${a.time}</td><td>${a.user}</td><td>${a.action}</td><td style="font-family:Consolas;font-size:11px">${a.resource}</td>
    <td style="font-family:Consolas;font-size:9px;color:var(--muted)" title="${a.prev_hash||''}">${(a.prev_hash||'').slice(0,10)}…</td>
    <td style="font-family:Consolas;font-size:9px;color:var(--green)" title="${a.hash||''}">${(a.hash||'').slice(0,10)}…</td>
    <td style="color:var(--muted);font-size:11px">${a.detail}</td></tr>`).join('')}
  </tbody></table>`;
  $('auditVerifyBtn')?.addEventListener('click',()=>{
    rebuildAuditChain(AUDIT_LOGS);
    renderAudit(filter);
    toast('哈希链验签完成 · '+(verifyAuditChain(AUDIT_LOGS)<0?'通过':'失败'), verifyAuditChain(AUDIT_LOGS)<0?'ok':'err');
  });
  $('auditTamperDemo')?.addEventListener('click',()=>{
    if(AUDIT_LOGS[2]) AUDIT_LOGS[2].detail='[篡改演示] 未授权权限变更';
    renderAudit(filter);
    toast('已模拟第 3 条记录被篡改','warn');
  });
}
function addAudit(action, user, resource, detail=''){
  const entry={time:new Date().toLocaleString('zh-CN'),user,action,resource,ip:'10.0.1.50',detail};
  entry.prev_hash=AUDIT_LOGS[0]?.hash||AUDIT_GENESIS;
  entry.hash=computeAuditHash(entry,entry.prev_hash);
  AUDIT_LOGS.unshift(entry);
  if(['修改权限','证书吊销','用户状态变更'].includes(action)&&typeof pushAbnormalAlert==='function'){
    pushAbnormalAlert(action+' · '+resource+(detail?(' · '+detail):''));
  }
}

// ========== 磁图版本历史/追溯 ==========
function renderMagAlt(tab){
  const main=$('magMainPanel');
  if(tab==='list'){ main.style.display='grid'; return; }
  main.style.display='none';
  let el=$('magAltPanel');
  if(!el){ el=document.createElement('div'); el.id='magAltPanel'; main.parentElement.appendChild(el); }
  if(tab==='history') el.innerHTML=`<div class="panel"><div class="panel-header">版本历史 · 华东试验场</div><div class="panel-body no-pad"><table><thead><tr><th>版本</th><th>发布日期</th><th>变更说明</th><th>状态</th><th>来源任务</th><th>操作</th></tr></thead><tbody>
    ${MAG_HISTORY.map(h=>`<tr><td>${h.ver}</td><td>${h.date}</td><td>${h.change}</td><td><span class="tag ${h.status==='当前生效'?'tag-online':h.status==='已过期'?'tag-fail':'tag-draft'}">${h.status}</span></td><td>${h.task}</td><td>${h.status==='当前生效'?'<button class="btn btn-sm btn-danger" data-rollback="'+h.ver+'">回滚</button>':'—'}</td></tr>`).join('')}
  </tbody></table></div></div>`;
  else if(tab==='vitality'){
    el.innerHTML=`<div class="panel"><div class="panel-header">版本活力 · 二级层 / 混合模式</div><div class="panel-body">
    <label class="map-layer-opt"><input type="checkbox" id="magHybridToggle"> 混合模式（σ 热力 + 覆盖格）</label>
    <div style="margin-top:12px;font-size:12px;line-height:2">
      <div><b>100m 层</b> <span class="tag tag-online">当前生效</span> · 覆盖率 87.3%</div>
      <div style="padding-left:16px;color:var(--muted)">↳ 50m 子层 <span class="tag tag-pending">灰度 20%</span></div>
      <div style="padding-left:16px;color:var(--muted)">↳ 25m 子层 <span class="tag tag-draft">未发布</span></div>
    </div>
    <button class="btn btn-sm" style="margin-top:12px" onclick="switchView('magmap')">查看覆盖地图</button>
  </div></div>`;
    el.querySelector('#magHybridToggle')?.addEventListener('change',e=>{ if(typeof toggleMagHybrid==='function') toggleMagHybrid(e.target.checked); });
  }
  else el.innerHTML=`<div class="panel"><div class="panel-header">关联追溯 · MAG-v2.3</div><div class="panel-body">
    <div style="font-size:12px;line-height:2">
      <div><b>磁图产品</b> MAG-001 v2.3</div>
      <div style="padding-left:20px;color:var(--muted)">↑ 生产任务 PROD-0044</div>
      <div style="padding-left:40px;color:var(--muted)">↑ 建图任务 MAP-2026-0301</div>
      <div style="padding-left:60px;color:var(--muted)">↑ 数据批次 D-88001~D-88005 (UAV-001)</div>
      <div style="padding-left:40px;color:var(--muted)">↑ 复测关联 MAG-v2.1 (漂移修正 DRIFT-Q3)</div>
      <div style="padding-left:20px;color:var(--muted)">↓ OTA 分发 → UAV-001, UAV-005, UAV-009</div>
    </div>
    <button class="btn btn-sm" style="margin-top:12px" onclick="switchView('data')">查看原始数据</button>
  </div></div>`;
  el.querySelectorAll('[data-rollback]')?.forEach(b=>b.addEventListener('click',()=>openModal('magRollback',b.dataset.rollback)));
}

// ========== 设备子页 ==========
function promptModal(title, fields){
  return new Promise(function(resolve){
    const wrap=document.createElement('div');
    wrap.className='mag-prompt';
    wrap.style.cssText='position:fixed;inset:0;background:rgba(0,0,0,.55);z-index:9999;display:flex;align-items:center;justify-content:center';
    wrap.innerHTML='<div class="panel" style="width:400px;max-width:92vw;margin:0">'
      +'<div class="panel-header">'+title+'</div><div class="panel-body">'
      +fields.map(f=>'<div class="form-group" style="margin-bottom:10px"><label>'+f.label
        +'</label><input class="magPromptInp" data-k="'+f.key+'" '+(f.placeholder?'placeholder="'+f.placeholder+'"':'')+' value="'+(f.value||'')+'" style="width:100%"></div>').join('')
      +'</div><div style="display:flex;gap:8px;padding:0 16px 16px">'
      +'<button class="btn btn-primary" id="mpOk" style="flex:1">确定</button>'
      +'<button class="btn" id="mpCancel" style="flex:1">取消</button></div></div>';
    document.body.appendChild(wrap);
    const close=v=>{ if(wrap.parentNode) document.body.removeChild(wrap); resolve(v); };
    setTimeout(()=>wrap.querySelector('.magPromptInp')?.focus(),50);
    wrap.querySelector('#mpOk').addEventListener('click',()=>{
      const out={}; wrap.querySelectorAll('.magPromptInp').forEach(i=>{ out[i.dataset.k]=i.value; });
      close(out);
    });
    wrap.querySelector('#mpCancel').addEventListener('click',()=>close(null));
  });
}
function renderDevAlt(tab){
  const main=$('devMainPanel');
  const alt=$('devAltPanel');
  if(tab==='calib'&&typeof renderCalibCoeffPanel==='function'){ renderCalibCoeffPanel(); return; }
  if(tab==='list'){ main.style.display='grid'; alt.style.display='none'; return; }
  main.style.display='none'; alt.style.display='block';
  if(tab==='cert') alt.innerHTML=`<div class="panel"><div class="panel-header">设备证书 <button class="btn btn-sm" id="devCertIssueBtn">批量签发</button></div><div class="panel-body no-pad"><table><thead><tr><th>设备</th><th>证书 SN</th><th>签发日</th><th>到期日</th><th>状态</th><th>操作</th></tr></thead><tbody>
    ${DEV_CERTS.map(c=>`<tr><td>${c.dev}</td><td style="font-family:Consolas">${c.sn}</td><td>${c.issue}</td><td>${c.expire}</td><td><span class="tag ${c.status==='有效'?'tag-online':'tag-pending'}">${c.status}</span></td><td>${c.status==='有效'?`<button class="btn btn-sm" data-revoke="${c._backendId}">吊销</button>`:'—'}</td></tr>`).join('')}
  </tbody></table></div></div>`;
  else if(tab==='group') alt.innerHTML=`<div class="panel"><div class="panel-header">设备分组 <button class="btn btn-sm btn-primary" id="devGroupAddBtn">+ 新建分组</button></div><div class="panel-body">${DEV_GROUPS.map(g=>`<div style="padding:12px;margin-bottom:8px;background:var(--bg);border-radius:6px;border:1px solid var(--border)">
    <div style="font-weight:600;font-size:13px">${g.name}</div>
    <div style="font-size:11px;color:var(--muted);margin:4px 0">${g.desc}</div>
    <div style="font-size:12px">${g.members.map(m=>'<span class="tag tag-online" style="margin-right:4px">'+m+'</span>').join('')}</div>
  </div>`).join('')}</div></div>`;
  else alt.innerHTML=`<div class="panel"><div class="panel-header">回传/续传状态</div><div class="panel-body">${GW_TRANSFERS.map(t=>`<div style="padding:10px;margin-bottom:8px;background:var(--bg);border-radius:6px;border:1px solid var(--border)">
    <div class="stat-row"><span class="k">${t.dev}</span><span class="tag ${t.status==='传输中'?'tag-running':'tag-pending'}">${t.type}</span></div>
    <div class="progress-bar"><div class="progress-fill accent" style="width:${t.progress}%"></div></div>
    <div style="font-size:10px;color:var(--muted);margin-top:4px">${t.chunks} 分片 · ${t.progress}%</div>
  </div>`).join('')}<button class="btn btn-sm" onclick="switchView('gateway')">查看网关详情</button></div></div>`;
  alt.querySelectorAll('[data-revoke]')?.forEach(b=>b.addEventListener('click',async()=>{
    const cid=+b.dataset.revoke;
    const row=DEV_CERTS.find(c=>c._backendId===cid);
    const useBack=typeof MagApi!=='undefined'&&MagApi.shouldUseBackend&&MagApi.shouldUseBackend();
    if(useBack){
      try{
        await MagApi.revokeCert(cid,'手动吊销');
        toast('证书已吊销：'+(row?row.dev:cid));
        await MagApi.loadBackendDevices();
      }catch(e){ toast('吊销失败：'+e.message,'warn'); }
      return;
    }
    toast('证书已吊销：'+(row?row.dev:cid),'warn'); addAudit('证书吊销','admin',cid);
  }));
  alt.querySelector('#devCertIssueBtn')?.addEventListener('click',async()=>{
    const useBack=typeof MagApi!=='undefined'&&MagApi.shouldUseBackend&&MagApi.shouldUseBackend();
    const knownDevs=(typeof DEVICES!=='undefined')?DEVICES.map(d=>d.id):[];
    const missing=knownDevs.filter(sn=>!DEV_CERTS.some(c=>c.dev===sn));
    if(!missing.length){ toast('所有已知设备均已签发证书'); return; }
    if(!useBack){ toast('批量签发（后端模式）','warn'); return; }
    try{
      for(let i=0;i<missing.length;i++){
        const dev=(typeof DEVICES!=='undefined')?DEVICES.find(d=>d.id===missing[i]):null;
        if(!dev||dev._backendId==null) continue;
        await MagApi.magSend('POST','/mag/cert',{
          deviceId:dev._backendId,
          certSn:'CERT-'+missing[i],
          status:'valid',
          notBefore:new Date().toISOString().slice(0,10)+' 00:00:00',
          notAfter:'2027-06-01 00:00:00'
        });
      }
      toast('批量签发完成：'+missing.length+' 台设备');
      await MagApi.loadBackendDevices();
    }catch(e){ toast('批量签发失败：'+e.message,'warn'); }
  });
  alt.querySelector('#devGroupAddBtn')?.addEventListener('click',async()=>{
    const v=await promptModal('新建设备分组',[
      {key:'name',label:'分组名称'},
      {key:'desc',label:'分组说明'},
      {key:'members',label:'成员 SN（逗号分隔）',placeholder:'UAV-001,UAV-003,…'}
    ]);
    if(!v||!v.name||!v.name.trim()) return;
    const members=v.members.trim()?v.members.split(',').map(s=>s.trim()).filter(Boolean):[];
    const useBack=typeof MagApi!=='undefined'&&MagApi.shouldUseBackend&&MagApi.shouldUseBackend();
    if(useBack){
      try{
        await MagApi.createGroup({name:v.name.trim(),description:v.desc.trim(),members:members});
        toast('分组已创建：'+v.name.trim());
        await MagApi.loadBackendDevices();
      }catch(e){ toast('分组创建失败：'+e.message,'warn'); }
    } else {
      DEV_GROUPS.push({name:v.name.trim(),members:members,desc:v.desc.trim()||'—',_backendId:null});
      toast('分组已创建：'+v.name.trim());
    }
    renderDevAlt('group');
  });
}

// ========== 运维子页 ==========
function renderOpsAlt(tab){
  state.opsTab=tab;
  const el=$('opsContent');
  const postPanel=$('postUiPanel');
  if(postPanel) postPanel.innerHTML='';
  if(tab==='monitor'&&typeof renderMonitorDashboard==='function'){ renderMonitorDashboard(el); return; }
  if(tab==='containers'&&typeof renderContainerMetrics==='function'){ renderContainerMetrics(el); return; }
  if(tab==='mapping'&&typeof renderRuntimeMapping==='function'){ renderRuntimeMapping(el); return; }
  if(tab==='icons'&&typeof renderIconSystem==='function'){ renderIconSystem(el); return; }
  if(tab==='postui'){ el.innerHTML=''; if(typeof renderPostUiPanel==='function') renderPostUiPanel(); return; }
  if(tab==='svc') el.innerHTML=`<div class="grid-2"><div class="panel"><div class="panel-header">服务状态</div><div class="panel-body no-pad"><table><thead><tr><th>服务</th><th>状态</th><th>副本</th><th>CPU</th><th>内存</th><th>操作</th></tr></thead><tbody id="svcTable"></tbody></table></div></div>
    <div class="panel"><div class="panel-header">运维操作</div><div class="panel-body" style="display:flex;flex-direction:column;gap:10px">
      <button class="btn" id="backupBtn">立即备份</button><button class="btn" id="upgradeBtn">版本升级</button><button class="btn btn-danger" id="rollbackBtn">一键回滚</button><div id="deployInfo"></div></div></div></div>`;
  else if(tab==='logs'&&typeof renderLogTrace==='function'){ renderLogTrace(el); return; }
  else if(tab==='logs') el.innerHTML=`<div class="panel"><div class="panel-header">日志检索</div><div class="panel-body">
    <div class="form-row"><div class="form-group" style="margin:0"><label>服务</label><select id="logSvc"><option>device-gateway</option><option>mag-processor</option><option>ruoyi-admin</option></select></div>
    <div class="form-group" style="margin:0"><label>级别</label><select><option>全部</option><option>ERROR</option><option>WARN</option><option>INFO</option></select></div></div>
    <button class="btn btn-sm btn-primary" id="logSearchBtn">检索</button></div>
    <div class="panel-body" style="font-family:Consolas,monospace;font-size:11px;max-height:300px;overflow-y:auto;border-top:1px solid var(--border)" id="logResults">
      <div style="color:var(--red)">[ERROR] device-gateway connection pool exhausted</div>
      <div style="color:var(--yellow)">[WARN] mag-processor GPU-01 load 89%</div>
      <div style="color:var(--muted)">[INFO] ruoyi-admin user login: zhanggui</div>
    </div></div>`;
  else el.innerHTML=`<div class="panel"><div class="panel-header">备份恢复 <button class="btn btn-sm" id="backupBtn2">立即备份</button></div><div class="panel-body no-pad"><table><thead><tr><th>备份 ID</th><th>类型</th><th>大小</th><th>时间</th><th>状态</th><th>操作</th></tr></thead><tbody>
    ${[['BK-092','全量','12.4 GB','2026-09-08 06:00','成功'],['BK-091','增量','2.1 GB','2026-09-07 06:00','成功'],['BK-090','全量','12.1 GB','2026-09-06 06:00','成功']].map(b=>`<tr><td>${b[0]}</td><td>${b[1]}</td><td>${b[2]}</td><td>${b[3]}</td><td><span class="tag tag-online">${b[4]}</span></td><td><button class="btn btn-sm" data-restore="${b[0]}">恢复</button></td></tr>`).join('')}
  </tbody></table></div></div>`;
  if(tab==='svc') renderOps();
  el.querySelectorAll('[data-restore]')?.forEach(b=>b.addEventListener('click',()=>toast('恢复演练：'+b.dataset.restore,'warn')));
  $('backupBtn')?.addEventListener('click',()=>toast('备份任务已启动'));
  $('backupBtn2')?.addEventListener('click',()=>toast('备份任务已启动'));
  $('upgradeBtn')?.addEventListener('click',()=>openModal('upgrade'));
  $('rollbackBtn')?.addEventListener('click',()=>openModal('rollback'));
  $('logSearchBtn')?.addEventListener('click',()=>toast('检索完成，3 条匹配'));
}

// ========== GIS 禁飞冲突检测 ==========
async function checkGisConflict(){
  const useBack=typeof MagApi!=='undefined'&&MagApi.shouldUseBackend&&MagApi.shouldUseBackend();
  if(useBack){
    try{
      const pid=typeof MagApi.resolveBackendProjectId==='function'?MagApi.resolveBackendProjectId(state.projectId):1;
      let geometry=null;
      if(typeof checkRouteNfzConflict==='function'){
        const local=checkRouteNfzConflict();
        if(local&&local.route) geometry=local.route;
      }
      const body={projectId:pid,geometry:geometry||{type:'LineString',coordinates:[[121.44,31.22],[121.46,31.24]]}};
      const vo=await MagApi.checkSpatialConflict(body);
      if(vo&&vo.hasConflict) toast('检测到禁飞冲突','warn');
      else toast('未发现禁飞冲突');
    }catch(e){
      toast('冲突检测失败：'+e.message,'warn');
    }
    openModal('conflict');
    return;
  }
  const c=typeof checkRouteNfzConflict==='function'?checkRouteNfzConflict():{hasConflict:false};
  if(c.hasConflict) toast('检测到禁飞冲突','warn');
  else toast('未发现禁飞冲突');
  openModal('conflict');
}

// ========== 回放增强 ==========
function renderReplayTracks(){
  const el=$('replayTracks'); if(!el) return;
  el.innerHTML=`<div class="chart-label">时间轴事件标记</div><div class="timeline" style="margin:8px 14px 14px;height:28px" id="eventTimeline">
    ${REPLAY_EVENTS.map(e=>`<div class="timeline-event" style="left:${e.pos*100}%;background:${e.type==='fail'?'var(--red)':e.type==='warn'?'var(--yellow)':'var(--accent)'}" title="${e.label}" data-pos="${e.pos}"></div>`).join('')}
    <div class="timeline-thumb" id="eventThumb" style="left:${state.replayPos*100}%"></div>
  </div>
  <div style="padding:0 14px 10px;font-size:11px;color:var(--muted)">保护等级 PL: <span id="plValue" style="color:var(--green)">2.1m</span> · 匹配得分: <span id="matchScoreValue" style="color:var(--green)">0.84</span> · 导航状态: <span id="navStateValue" class="tag tag-online">normal</span> · 置信度: <span id="confValue">0.94</span></div>`;
  el.querySelectorAll('.timeline-event').forEach(ev=>ev.addEventListener('click',()=>{ setReplayPos(+ev.dataset.pos); toast('跳转：'+ev.title); }));
}
function drawGnssReplayChart(){
  const n=200;
  const pl=Array.from({length:n},(_,i)=>{const p=state.replayPos*n;if(Math.abs(i-p)<15)return 0.9; return 0.5+Math.random()*.3;});
  const conf=Array.from({length:n},(_,i)=>0.85+Math.random()*.1);
  drawLineChart('gnssChart',[pl,conf],['#f85149','#3fb950'],state.replayPos);
  const plEl=$('plValue'), confEl=$('confValue');
  if(typeof enhanceReplayNavMetrics==='function') enhanceReplayNavMetrics();
  else {
    if(plEl){ const v=(2+Math.sin(state.replayPos*10)*1.5).toFixed(1); plEl.textContent=v+'m'; plEl.style.color=v>3?'var(--red)':'var(--green)'; }
    if(confEl) confEl.textContent=(0.9-Math.abs(state.replayPos-0.68)*0.3).toFixed(2);
  }
}

// ========== 用户中心 ==========
function openUserCenter(){
  const r=ROLES[state.roleIdx];
  $('modalContent').innerHTML=`<h3>用户中心 · ${r.name}</h3>
    <div class="stat-row"><span class="k">角色</span><span>${r.role}</span></div>
    <div class="stat-row"><span class="k">权限模块</span><span style="font-size:11px">${r.perms.join(', ')}</span></div>
    <div class="stat-row"><span class="k">会话</span><span style="color:var(--green)">活跃 · TLS 1.3</span></div>
    <div class="form-group" style="margin-top:12px"><label>修改密码</label><input type="password" placeholder="新密码"></div>
    <div class="modal-actions"><button class="btn" onclick="closeModal()">关闭</button><button class="btn btn-danger" id="logoutBtn">退出登录</button></div>`;
  $('modalOverlay').classList.add('open');
  $('logoutBtn').addEventListener('click',()=>{ closeModal(); $('loginOverlay').style.display='flex'; toast('已退出登录'); });
}

// ========== V2 初始化绑定 ==========
function initV2(){
  initLogin();
  // 设备 tabs
  $('devTabs')?.addEventListener('click',e=>{
    if(!e.target.dataset.dt) return;
    document.querySelectorAll('#devTabs .tab').forEach(t=>t.classList.remove('active'));
    e.target.classList.add('active');
    renderDevAlt(e.target.dataset.dt);
  });
  // 磁图 tabs
  $('magTabs')?.addEventListener('click',e=>{
    if(!e.target.dataset.mt) return;
    document.querySelectorAll('#magTabs .tab').forEach(t=>t.classList.remove('active'));
    e.target.classList.add('active');
    renderMagAlt(e.target.dataset.mt);
  });
  // 运维 tabs
  $('opsTabs')?.addEventListener('click',e=>{
    if(!e.target.dataset.ot) return;
    document.querySelectorAll('#opsTabs .tab').forEach(t=>t.classList.remove('active'));
    e.target.classList.add('active');
    renderOpsAlt(e.target.dataset.ot);
  });
  // API tabs
  $('apiTabs')?.addEventListener('click',e=>{
    if(!e.target.dataset.at) return;
    document.querySelectorAll('#apiTabs .tab').forEach(t=>t.classList.remove('active'));
    e.target.classList.add('active');
    renderApi(e.target.dataset.at);
  });
  // 审计
  $('auditSearchBtn')?.addEventListener('click',()=>renderAudit({user:$('auditUser').value,action:$('auditAction').value}));
  $('auditExportBtn')?.addEventListener('click',()=>toast('审计日志已导出 CSV'));
  $('auditTamperDemoTop')?.addEventListener('click',()=>{
    if(AUDIT_LOGS[2]) AUDIT_LOGS[2].detail='[篡改演示] 未授权权限变更';
    renderAudit({user:$('auditUser')?.value,action:$('auditAction')?.value});
    toast('已模拟第 3 条记录被篡改','warn');
  });
  $('auditVerifyBtnTop')?.addEventListener('click',()=>{
    rebuildAuditChain(AUDIT_LOGS);
    renderAudit({user:$('auditUser')?.value,action:$('auditAction')?.value});
    toast('哈希链验签完成 · '+(verifyAuditChain(AUDIT_LOGS)<0?'通过':'失败'), verifyAuditChain(AUDIT_LOGS)<0?'ok':'err');
  });
  $('exportTasksBtn')?.addEventListener('click',()=>exportReport('tasks'));
  $('exportProdBtn')?.addEventListener('click',()=>exportReport('production'));
  $('exportAlarmsBtn')?.addEventListener('click',()=>exportReport('alarms'));
  $('projectSwitcher')?.addEventListener('change',e=>switchProject(e.target.value));
  // 曲线
  async function reloadCurveSeries(){
    if(typeof MagApi!=='undefined'&&MagApi.shouldUseBackend&&MagApi.shouldUseBackend()){
      try{ await MagApi.loadCurveSeries(MagApi.getCurveQueryParams()); }
      catch(e){ console.warn('[MagApi] curves/series failed', e); }
    }
    drawCurveCharts();
  }
  $('curveLoadBtn')?.addEventListener('click',()=>{ reloadCurveSeries().then(()=>toast('曲线已加载')); });
  $('curveTask')?.addEventListener('change',()=>reloadCurveSeries());
  $('curveDev')?.addEventListener('change',()=>reloadCurveSeries());
  $('curveCompareBtn')?.addEventListener('click',()=>toast('对比模式：叠加显示两次采集','ok'));
  // 网关
  $('simResumeBtn')?.addEventListener('click',simResume);
  // GIS
  $('gisConflictBtn')?.addEventListener('click',checkGisConflict);
  if(typeof initRoutePreview==='function') initRoutePreview();
  $('replayView2d')?.addEventListener('click',()=>{ state.replayViewMode='2d'; if(typeof syncReplayViewMode==='function') syncReplayViewMode(); });
  $('replayView3d')?.addEventListener('click',()=>{ state.replayViewMode='3d'; if(typeof syncReplayViewMode==='function') syncReplayViewMode(); });
  $('replayTaskSel')?.addEventListener('change',e=>{
    const id=e.target.value.split(' · ')[0];
    state.replayMissionId=id;
    if(typeof setHashRoute==='function') setHashRoute('/data/replay/'+id);
    if(typeof updateReplayMissionTag==='function') updateReplayMissionTag();
    const reloadReplay=()=>{
      if(typeof drawReplayCharts==='function') drawReplayCharts();
      if(typeof drawGnssReplayChart==='function') drawGnssReplayChart();
      if(typeof renderReplayTracks==='function') renderReplayTracks();
      if(typeof syncReplayViewMode==='function') syncReplayViewMode();
      else if(typeof drawMap==='function') drawMap('replayMap',{trajectory:true,replayPos:state.replayPos});
      if(typeof updateReplayUI==='function') updateReplayUI();
      if(typeof syncVisionFrames==='function') syncVisionFrames(state.replayPos);
    };
    if(typeof MagApi!=='undefined'&&MagApi.shouldUseBackend&&MagApi.shouldUseBackend()){
      MagApi.loadReplayBundle(id).then(reloadReplay).catch(err=>console.warn('[MagApi] replay bundle failed', err));
    }else reloadReplay();
  });
  $('gisImportBtn')?.addEventListener('click',()=>{
    if(typeof canWriteSpatial==='function'&&!canWriteSpatial()){ toast('无写权限，无法导入','warn'); return; }
    $('gisImportFile')?.click();
  });
  $('gisExportBtn')?.addEventListener('click',()=>{ if(typeof downloadProjectGeoJSON==='function') downloadProjectGeoJSON(); });
  $('gisView2d')?.addEventListener('click',()=>{ state.gisViewMode='2d'; if(typeof syncGisViewMode==='function') syncGisViewMode(); });
  $('gisView3d')?.addEventListener('click',()=>{ state.gisViewMode='3d'; if(typeof syncGisViewMode==='function') syncGisViewMode(); });
  ['dashMap','monitorMap','planMap'].forEach(function(mapId){
    if(typeof ensureMapViewSwitch==='function') ensureMapViewSwitch(mapId);
  });
  $('gisWmsToggle')?.addEventListener('change',e=>{
    state.mapOverlays.wms=e.target.checked;
    if(typeof setMapOverlay==='function') setMapOverlay('gisMap','wms',e.target.checked);
  });
  $('gisWmtsToggle')?.addEventListener('change',e=>{
    state.mapOverlays.wmts=e.target.checked;
    if(typeof setMapOverlay==='function') setMapOverlay('gisMap','wmts',e.target.checked);
  });
  $('gisBasemapBtn')?.addEventListener('click',()=>{
    if(state.gisViewMode!=='3d'){ toast('请先切换到 3D 视图','warn'); return; }
    if(typeof cycleImageryProvider==='function') cycleImageryProvider('gisMap');
  });
  $('gisTerrainBtn')?.addEventListener('click',()=>{
    if(state.gisViewMode!=='3d'){ toast('请先切换到 3D 视图','warn'); return; }
    state.gisTerrain=!state.gisTerrain;
    if(typeof applyCesiumTerrainFor==='function') applyCesiumTerrainFor('gisMap',state.gisTerrain);
  });
  $('gisBuildingWhiteBtn')?.addEventListener('click',async()=>{
    if(state.gisViewMode!=='3d'){ toast('请先切换到 3D 视图','warn'); return; }
    const next=!state.gisBuildingWhite;
    if(typeof toggleCesiumBuildingWhite!=='function') return;
    const ok=await toggleCesiumBuildingWhite('gisMap',next);
    if(!ok) state.gisBuildingWhite=false;
    $('gisBuildingWhiteBtn')?.classList.toggle('active',!!state.gisBuildingWhite);
    $('gis3DTilesBtn')?.classList.toggle('active',!!state.gisBuildingWhite);
  });
  $('gisBuildingOpacity')?.addEventListener('input',e=>{
    const v=Math.max(0.1,Math.min(1,Number(e.target.value)/100));
    state.gisBuildingOpacity=v;
    $('gisBuildingOpacityVal').textContent=Math.round(v*100)+'%';
    if(typeof updateBuildingWhiteOpacity==='function') updateBuildingWhiteOpacity(v);
  });
  $('replayTerrainBtn')?.addEventListener('click',()=>{
    if(state.replayViewMode!=='3d'){ toast('请先切换到 3D 回放','warn'); return; }
    state.replayTerrain=!state.replayTerrain;
    if(typeof applyCesiumTerrainFor==='function') applyCesiumTerrainFor('replayMap',state.replayTerrain);
  });
  $('gisImportFile')?.addEventListener('change',e=>{
    const file=e.target.files?.[0]; if(!file) return;
    const reader=new FileReader();
    reader.onload=()=>{
      try{
        const n=importGeoJSONText(reader.result,state.projectId);
        renderGisTree(); if(typeof syncGisViewMode==='function') syncGisViewMode();
        toast('GeoJSON 导入成功：'+n+' 个空间对象');
        addAudit('导入 GeoJSON',ROLES[state.roleIdx].name,file.name);
      }catch(err){ toast('GeoJSON 解析失败','warn'); }
      e.target.value='';
    };
    reader.readAsText(file);
  });
  $('gisSearch')?.addEventListener('input',e=>{
    state.gisSearch=e.target.value;
    if(state.gisLeftTab==='catalog'&&typeof renderGisTypeCatalog==='function') renderGisTypeCatalog();
    else renderGisTree();
  });
  // 用户中心
  $('roleSwitcher').addEventListener('dblclick',openUserCenter);
  renderOpsAlt('svc');
  renderApi('rest');
}
