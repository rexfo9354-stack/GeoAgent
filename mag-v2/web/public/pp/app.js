/* 地磁导航平台 · 交互原型逻辑 */
'use strict';

// ========== 数据 ==========
const ROLES = [
  { name:'张规划', role:'任务规划员', avatar:'张', perms:['dashboard','gis','gis-type-catalog','tasks','mission-plan','devices','data','magmap','monitor','replay','curves','alerts','gateway'] },
  { name:'李审核', role:'任务审核员', avatar:'李', perms:['dashboard','tasks','monitor','replay','alerts','audit'] },
  { name:'王飞', role:'飞行操作员', avatar:'王', perms:['dashboard','tasks','devices','monitor','replay','alerts','gateway'] },
  { name:'赵算法', role:'数据分析工程师', avatar:'赵', perms:['dashboard','data','production','magmap','monitor','replay','curves','alerts','algo','python','datasource'] },
  { name:'admin', role:'系统管理员', avatar:'A', perms:['dashboard','gis','gis-type-catalog','tasks','mission-plan','devices','data','production','magmap','monitor','replay','curves','alerts','audit','api','gateway','system','ops','algo','python','datasource','gaps'] },
];
const NAV = [
  { group:'概览', items:[{id:'dashboard',icon:'◆',label:'工作台'}] },
  { group:'业务', items:[
    {id:'gis',icon:'◇',label:'GIS 资源管理'},
    {id:'tasks',icon:'✈',label:'飞行任务'},
    {id:'mission-plan',icon:'🗺',label:'航线规划'},
    {id:'devices',icon:'⚙',label:'终端管控'},
    {id:'data',icon:'☰',label:'数据中心'},
    {id:'curves',icon:'📈',label:'数据曲线'},
  ]},
  { group:'生产', items:[
    {id:'production',icon:'⚡',label:'磁图生产'},
    {id:'magmap',icon:'☀',label:'磁图产品库'},
    {id:'algo',icon:'🧮',label:'分析算法'},
    {id:'python',icon:'🐍',label:'算法调度'},
    {id:'datasource',icon:'🗄',label:'数据源'},
  ]},
  { group:'监控', items:[
    {id:'monitor',icon:'◎',label:'实时监控'},
    {id:'replay',icon:'▶',label:'数据回放'},
    {id:'gateway',icon:'⇄',label:'通信网关'},
    {id:'alerts',icon:'⚠',label:'告警中心', badge:true},
  ]},
  { group:'系统', items:[
    {id:'audit',icon:'📋',label:'审计中心'},
    {id:'api',icon:'🔗',label:'接口管理'},
    {id:'ops',icon:'🔧',label:'运维中心'},
    {id:'gaps',icon:'☑',label:'需求对照'},
  ]},
];

let state = {
  roleIdx: 0,
  view: 'dashboard',
  projectId: 'proj-east',
  selectedTask: null,
  selectedDev: 'UAV-001',
  selectedGis: 0,
  selectedGisId: 'SO-002',
  selectedExpAreaId: 'ea-east-a',
  selectedGeoNodeId: 'ea-east-a',
  gisTreeExpanded: null,
  selectedMag: 0,
  taskTypeTab: 'all',
  taskStatusFilter: '',
  alertTab: 'all',
  telemFilter: 'all',
  drawerStep: 0,
  drawerMode: null,
  replayPos: 0.35,
  replayPlaying: false,
  prodStep: 2,
  prodProgress: 72,
  gisTool: 'pan',
  gisDrawTarget: 'selected',
  gisSearch: '',
  gisQueryHits: [],
  gisViewMode: '2d',
  gisPropTab: 'props',
  mapOverlays: { wms: true, wmts: false },
  routePreview: { active: false, playing: false, progress: 0, speed: 1, nfzWarned: false },
  replayViewMode: '2d',
  replayMissionId: null,
  coverageHeatmap: true,
  webglSupported: true,
  gisTerrain: true,
  replayTerrain: true,
  gisBuildingWhite: false,
  gisBuildingOpacity: 0.75,
  gisBuildingTilesetUrl: '',
  cesiumIonToken: typeof window !== 'undefined' ? (window.CESIUM_ION_TOKEN || '') : '',
  lang: 'zh',
  userPattern: 'standard',
  showAdsBada: true,
  opsTab: 'svc',
  force403: false,
  todos: [
    { text:'审核：建图任务 MAP-2026-0312', color:'var(--yellow)', action:()=>openTaskDetail('MAP-2026-0312'), done:false },
    { text:'审核：复测任务 RET-2026-0089', color:'var(--yellow)', action:()=>openTaskDetail('RET-2026-0089'), done:false },
    { text:'审核：标定任务 CAL-2026-0022', color:'var(--yellow)', action:()=>openTaskDetail('CAL-2026-0022'), done:false },
    { text:'磁图 MAG-v2.3 将于 7 天后过期', color:'var(--orange)', action:()=>switchView('magmap'), done:false },
    { text:'生产任务 PROD-0042 处理失败', color:'var(--red)', action:()=>switchView('production'), done:false },
  ],
  devPositions: {
    'UAV-001':{lon:121.46,lat:31.22},
    'UAV-003':{lon:121.49,lat:31.25},
    'UAV-005':{lon:121.45,lat:31.20},
    'UAV-009':{lon:121.47,lat:31.23},
  },
};

/** Vue 嵌入 / RuoYi 宿主：初始为空，由 MagApi.hydrateAppData + 各页 bootstrap 从 Java 接口灌入 */
function _magApiMode(){
  if(typeof MagApi!=='undefined'&&MagApi.shouldUseBackend&&MagApi.shouldUseBackend()) return true;
  return !!(window.__MAG_VUE_HOST__||window.__MAG_EMBED__);
}

const _MOCK_TASKS = [
  {id:'MAP-2026-0312',type:'建图',name:'华东A区建图',status:'待审核',smState:'PENDING_REVIEW',dev:'—',progress:0,time:'2026-09-08 09:00',region:'华东试验场',waypoints:24,sampleRate:100,magMap:null,projectId:'proj-east'},
  {id:'MAP-2026-0308',type:'建图',name:'西北管廊建图',status:'执行中',smState:'EXECUTING',dev:'UAV-001',progress:67,time:'2026-09-07 14:00',region:'西北管廊区',waypoints:18,sampleRate:100,magMap:null,projectId:'proj-nw'},
  {id:'RET-2026-0089',type:'复测',name:'MAG-v2.1 复测',status:'待审核',smState:'PENDING_REVIEW',dev:'—',progress:0,time:'2026-09-08 10:30',region:'华东试验场',waypoints:12,sampleRate:50,magMap:'v2.1',projectId:'proj-east'},
  {id:'GNSS-2026-0015',type:'GNSS',name:'拒止环境导航测试',status:'执行中',smState:'EXECUTING',dev:'UAV-003',progress:45,time:'2026-09-08 07:00',region:'华东试验场',waypoints:8,sampleRate:20,magMap:'v2.3',protectionLevel:2.1,projectId:'proj-east'},
  {id:'MAP-2026-0301',type:'建图',name:'B区补测',status:'已归档',smState:'ARCHIVED',dev:'UAV-005',progress:100,time:'2026-09-05 08:00',region:'华东试验场',waypoints:16,sampleRate:100,magMap:null,projectId:'proj-east'},
  {id:'MAP-2026-0298',type:'建图',name:'C区初测',status:'失败',smState:'FAILED',dev:'UAV-007',progress:32,time:'2026-09-04 16:00',region:'华东试验场',waypoints:20,sampleRate:100,magMap:null,projectId:'proj-east'},
  {id:'MAP-2026-0310',type:'建图',name:'D区建图',status:'已通过',smState:'APPROVED',dev:'—',progress:0,time:'2026-09-08 11:00',region:'华东试验场',waypoints:20,sampleRate:100,magMap:null,projectId:'proj-east'},
];
let TASKS = _magApiMode() ? [] : _MOCK_TASKS.slice();
const _MOCK_DEVICES = [
  {id:'UAV-001',model:'DJI-M300',smState:'BUSY',battery:78,task:'MAP-0308',map:'v2.3',fw:'1.8.2',signal:-62,cert:'有效 · 2027-03',projectId:'proj-east'},
  {id:'UAV-003',model:'DJI-M300',smState:'BUSY',battery:62,task:'GNSS-0015',map:'v2.1',fw:'1.8.2',signal:-58,cert:'有效 · 2027-01',projectId:'proj-east'},
  {id:'UAV-005',model:'自研-T1',smState:'ONLINE',battery:91,task:'—',map:'v2.3',fw:'1.8.0',signal:-55,cert:'有效 · 2027-06',projectId:'proj-east'},
  {id:'UAV-007',model:'自研-T1',smState:'OFFLINE',battery:null,task:'—',map:'v2.1',fw:'1.7.5',signal:null,cert:'有效 · 2026-12',projectId:'proj-east'},
  {id:'UAV-009',model:'DJI-M300',smState:'ONLINE',battery:55,task:'—',map:'v2.3',fw:'1.8.2',signal:-65,cert:'有效 · 2027-03',projectId:'proj-east'},
  {id:'UAV-010',model:'DJI-M300',smState:'UPDATING',battery:88,task:'—',map:'v2.3',fw:'1.8.2→1.9.0',signal:-60,cert:'有效 · 2027-03',projectId:'proj-east'},
  {id:'UAV-011',model:'自研-T1',smState:'FAULT',battery:15,task:'—',map:'v2.1',fw:'1.7.5',signal:-72,cert:'有效 · 2026-12',projectId:'proj-nw'},
  {id:'UAV-012',model:'自研-T1',smState:'REGISTERED',battery:null,task:'—',map:'—',fw:'—',signal:null,cert:'待签发',projectId:'proj-demo'},
  {id:'UAV-013',model:'DJI-M300',smState:'RETIRED',battery:null,task:'—',map:'v1.8',fw:'1.6.0',signal:null,cert:'已吊销',projectId:'proj-east'},
];
let DEVICES = _magApiMode() ? [] : _MOCK_DEVICES.slice();
const _MOCK_GIS_OBJECTS = [
  {id:'SO-001',type:'项目区域',objType:'project_area',name:'A区项目范围',color:'#58a6ff',checked:true,geometry:{kind:'polygon',ring:SPATIAL.REGION_EAST},coords:'121.43–121.51°E, 31.19–31.27°N',creator:'张规划',updated:'2026-09-07',projectId:'proj-east',expAreaId:'ea-east-a'},
  {id:'SO-002',type:'机场点位',objType:'airport_point',name:'主起降场',color:'#3fb950',checked:true,geometry:{kind:'point',coord:SPATIAL.AIRPORT,heading:45,bufferM:50},coords:'121.435°E, 31.195°N',creator:'张规划',updated:'2026-09-01',projectId:'proj-east',expAreaId:'ea-east-a'},
  {id:'SO-003',type:'空中管廊',objType:'airway_corridor',name:'A区管廊',color:'#3fb950',checked:true,geometry:{kind:'line',coords:SPATIAL.AIRWAY},coords:'折线 4 点',creator:'张规划',updated:'2026-09-05',projectId:'proj-east',expAreaId:'ea-east-a'},
  {id:'SO-004',type:'禁飞区',objType:'restricted_zone',name:'军事管制区',color:'#f85149',checked:true,geometry:{kind:'polygon',ring:SPATIAL.NFZ_EAST},coords:'121.48–121.50°E',creator:'admin',updated:'2026-08-20',validTo:'2027-12-31',projectId:'proj-east',expAreaId:'ea-east-a'},
  {id:'SO-005',type:'高度层',objType:'flight_level',name:'100m 层',color:'#8b949e',checked:true,geometry:{kind:'polygon',ring:SPATIAL.FLIGHT_LEVEL_RING,altMin:95,altMax:105},coords:'100m ± 5m',creator:'张规划',updated:'2026-09-01',projectId:'proj-east',expAreaId:'ea-east-a'},
  {id:'SO-006',type:'作业航线',objType:'operation_route',name:'MAP-0312 航线',color:'#d29922',checked:true,geometry:{kind:'line',coords:SPATIAL.ROUTE,waypointCount:24},coords:'24 航点',creator:'张规划',updated:'2026-09-08',projectId:'proj-east',expAreaId:'ea-east-a'},
  {id:'SO-007',type:'安全边界',objType:'safety_boundary',name:'A区边界',color:'#58a6ff',checked:true,geometry:{kind:'polygon',ring:SPATIAL.SAFETY_EAST,bufferM:50},coords:'缓冲 50m',creator:'张规划',updated:'2026-09-07',projectId:'proj-east',expAreaId:'ea-east-a'},
  {id:'SO-010',type:'项目区域',objType:'project_area',name:'B区项目范围',color:'#58a6ff',checked:true,geometry:{kind:'polygon',ring:SPATIAL.REGION_EAST_B},coords:'121.43–121.47°E, 31.19–31.23°N',creator:'张规划',updated:'2026-09-08',projectId:'proj-east',expAreaId:'ea-east-b'},
  {id:'SO-011',type:'机场点位',objType:'airport_point',name:'B区起降点',color:'#3fb950',checked:false,geometry:{kind:'point',coord:SPATIAL.AIRPORT_B,heading:90,bufferM:40},coords:'121.432°E, 31.192°N',creator:'张规划',updated:'2026-09-08',projectId:'proj-east',expAreaId:'ea-east-b'},
  {id:'SO-012',type:'作业航线',objType:'operation_route',name:'B区补测航线',color:'#d29922',checked:true,geometry:{kind:'line',coords:SPATIAL.ROUTE_B,waypointCount:12},coords:'12 航点',creator:'张规划',updated:'2026-09-08',projectId:'proj-east',expAreaId:'ea-east-b'},
  {id:'SO-013',type:'高度层',objType:'flight_level',name:'100m 层',color:'#8b949e',checked:true,geometry:{kind:'polygon',ring:SPATIAL.REGION_EAST_B,altMin:95,altMax:105},coords:'100m ± 5m',creator:'张规划',updated:'2026-09-08',projectId:'proj-east',expAreaId:'ea-east-b'},
  {id:'SO-008',type:'项目区域',objType:'project_area',name:'管廊试验段',color:'#58a6ff',checked:true,geometry:{kind:'polygon',ring:SPATIAL.REGION_NW},coords:'西北管廊试验段',creator:'张规划',updated:'2026-09-06',projectId:'proj-nw',expAreaId:'ea-nw-pipe'},
  {id:'SO-009',type:'禁飞区',objType:'restricted_zone',name:'管廊禁入区',color:'#f85149',checked:true,geometry:{kind:'polygon',ring:SPATIAL.NFZ_NW},coords:'管廊核心区',creator:'admin',updated:'2026-08-15',projectId:'proj-nw',expAreaId:'ea-nw-pipe'},
  {id:'SO-014',type:'空中管廊',objType:'airway_corridor',name:'管廊中心线',color:'#3fb950',checked:true,geometry:{kind:'line',coords:SPATIAL.AIRWAY},coords:'折线 4 点',creator:'张规划',updated:'2026-09-06',projectId:'proj-nw',expAreaId:'ea-nw-pipe'},
  {id:'SO-015',type:'作业航线',objType:'operation_route',name:'管廊扫描航线',color:'#d29922',checked:false,geometry:{kind:'line',coords:SPATIAL.ROUTE,waypointCount:16},coords:'16 航点',creator:'张规划',updated:'2026-09-06',projectId:'proj-nw',expAreaId:'ea-nw-pipe'},
];
let GIS_OBJECTS = _magApiMode() ? [] : _MOCK_GIS_OBJECTS.slice();
const _MOCK_MAG_PRODUCTS = [
  {id:'MAG-001',name:'华东试验场',ver:'v2.3',alt:'100m',res:'5m',expire:'2026-09-15',sm3State:'CURRENT',status:'当前生效',sigma:'1.2 nT',drift:'DRIFT-2026-Q3',coverageRatio:87.3,projectId:'proj-east'},
  {id:'MAG-002',name:'华东试验场',ver:'v2.3',alt:'50m',res:'5m',expire:'2026-09-15',sm3State:'GRAY',status:'灰度中',sigma:'1.5 nT',drift:'DRIFT-2026-Q3',coverageRatio:81.2,projectId:'proj-east'},
  {id:'MAG-003',name:'西北管廊区',ver:'v1.8',alt:'100m',res:'10m',expire:'2026-08-20',sm3State:'DEPRECATED',status:'已失效',sigma:'2.0 nT',drift:'DRIFT-2026-Q2',coverageRatio:64.5,projectId:'proj-nw'},
  {id:'MAG-004',name:'华东试验场',ver:'v2.1',alt:'100m',res:'5m',expire:'2026-06-01',sm3State:'ARCHIVED',status:'已归档',sigma:'1.8 nT',drift:'DRIFT-2026-Q1',coverageRatio:90.1,projectId:'proj-east'},
  {id:'MAG-005',name:'华东试验场',ver:'v2.4',alt:'100m',res:'5m',expire:'—',sm3State:'PROCESSING',status:'生产中',sigma:'—',drift:'—',coverageRatio:0,projectId:'proj-east'},
];
let MAG_PRODUCTS = _magApiMode() ? [] : _MOCK_MAG_PRODUCTS.slice();
const _MOCK_ALERTS = [
  {id:1,level:'严重',time:'10:32:15',msg:'UAV-007 离线超时 30 分钟，任务 MAP-0298 中断',dev:'UAV-007',resolved:false,projectId:'proj-east'},
  {id:2,level:'警告',time:'09:45:00',msg:'MAG-v2.3 将于 7 天后过期，建议发起复测',dev:'—',resolved:false,projectId:'proj-east'},
  {id:3,level:'警告',time:'08:12:33',msg:'UAV-003 电量低于 30%',dev:'UAV-003',resolved:false,projectId:'proj-east'},
  {id:4,level:'信息',time:'07:00:00',msg:'PROD-0045 磁图解算阶段开始',dev:'—',resolved:false,projectId:'proj-east'},
  {id:5,level:'严重',time:'06:20:00',msg:'UAV-011 磁传感器故障上报',dev:'UAV-011',resolved:false,projectId:'proj-nw'},
];
let ALERTS = _magApiMode() ? [] : _MOCK_ALERTS.slice();
const _MOCK_PROD_QUEUE = [
  {id:'PROD-0045',src:'MAP-2026-0301',pri:'高',node:'GPU-01',progress:72,smState:'RUNNING',time:'2026-09-08 06:00',projectId:'proj-east'},
  {id:'PROD-0044',src:'MAP-2026-0295',pri:'中',node:'GPU-02',progress:100,smState:'SUCCEEDED',time:'2026-09-07 18:00',projectId:'proj-east'},
  {id:'PROD-0042',src:'MAP-2026-0298',pri:'中',node:'—',progress:45,smState:'FAILED',time:'2026-09-06 14:00',projectId:'proj-east'},
  {id:'PROD-0041',src:'RET-2026-0080',pri:'低',node:'—',progress:0,smState:'QUEUED',time:'2026-09-08 10:00',projectId:'proj-east'},
  {id:'PROD-0040',src:'MAP-2026-0308',pri:'高',node:'GPU-03',progress:0,smState:'SCHEDULED',time:'2026-09-08 11:00',projectId:'proj-nw'},
  {id:'PROD-0039',src:'MAP-2026-0285',pri:'中',node:'GPU-02',progress:30,smState:'RETRYING',time:'2026-09-05 09:00',projectId:'proj-east'},
  {id:'PROD-0038',src:'MAP-2026-0270',pri:'低',node:'—',progress:20,smState:'ABORTED',time:'2026-09-03 16:00',projectId:'proj-demo'},
  {id:'PROD-0037',src:'—',pri:'低',node:'—',progress:0,smState:'PENDING',time:'—',projectId:'proj-east'},
];
let PROD_QUEUE = _magApiMode() ? [] : _MOCK_PROD_QUEUE.slice();
const _MOCK_DATA_ALL = [
  {id:'D-88001',type:'地磁原始',task:'MAP-0312',dev:'UAV-001',time:'08:15:23',size:'128MB',hash:'OK'},
  {id:'D-88002',type:'IMU',task:'MAP-0312',dev:'UAV-001',time:'08:15:23',size:'32MB',hash:'OK'},
  {id:'D-88003',type:'GNSS',task:'MAP-0312',dev:'UAV-001',time:'08:15:23',size:'4MB',hash:'OK'},
  {id:'D-88004',type:'视觉图像',task:'MAP-0312',dev:'UAV-001',time:'08:16:01',size:'256MB',hash:'OK'},
  {id:'D-88005',type:'地磁原始',task:'MAP-0312',dev:'UAV-001',time:'08:30:00',size:'130MB',hash:'OK'},
  {id:'D-88006',type:'导航结果',task:'GNSS-0015',dev:'UAV-003',time:'09:00:12',size:'2MB',hash:'OK'},
];
let DATA_ALL = _magApiMode() ? [] : _MOCK_DATA_ALL.slice();
const STATUS_TAG = {'草稿':'tag-draft','配置中':'tag-draft','待审核':'tag-pending','已驳回':'tag-fail','已通过':'tag-pending','已发布':'tag-done','分发中':'tag-running','分发失败':'tag-fail','执行中':'tag-running','已暂停':'tag-pending','已完成':'tag-done','回收中':'tag-running','失败':'tag-fail','已归档':'tag-done','已取消':'tag-offline'};

let timers = { telem:null, replay:null, monitor:null, prod:null, clock:null, gwStream:null, routePreview:null };

function smLabel(key){ return (SM1_STATES.find(s=>s.key===key)||{}).label||key; }
function smIdx(key){ return SM1_STATES.findIndex(s=>s.key===key); }

// ========== 工具 ==========
function $(id){ return document.getElementById(id); }
function toast(msg, type='ok'){
  const t=$('toast');
  t.textContent=msg;
  t.className='toast show'+(type==='warn'?' warn':type==='err'?' err':'');
  clearTimeout(t._tm);
  t._tm=setTimeout(()=>t.classList.remove('show'),2800);
}
function hasPerm(v){ return ROLES[state.roleIdx].perms.includes(v); }

// ========== 导航 ==========
function buildNav(){
  const nav=$('nav');
  nav.innerHTML='';
  const perms=ROLES[state.roleIdx].perms;
  NAV.forEach(g=>{
    const vis=g.items.filter(i=>perms.includes(i.id));
    if(!vis.length) return;
    nav.innerHTML+=`<div class="nav-group">${g.group}</div>`;
    vis.forEach(i=>{
      const badge=i.badge?`<span class="nav-badge" id="alertBadge">${ALERTS.filter(a=>!a.resolved).length}</span>`:'';
      nav.innerHTML+=`<div class="nav-item${state.view===i.id?' active':''}" data-view="${i.id}"><span class="icon">${i.icon}</span> ${i.label}${badge}</div>`;
    });
  });
  nav.querySelectorAll('.nav-item').forEach(el=>el.addEventListener('click',()=>switchView(el.dataset.view)));
}
function switchView(view){
  if(typeof hide403==='function') hide403();
  if(!hasPerm(view)){
    if(typeof show403==='function') show403('当前角色无「'+view+'」模块权限 (RBAC)');
    else toast('当前角色无此模块权限','warn');
    return;
  }
  state.view=view;
  if(typeof setHashRoute==='function'&&!window.__MAG_VUE_HOST__){
    const pathMap=typeof VIEW_HASH_MAP!=='undefined'?VIEW_HASH_MAP:{dashboard:'/',gis:'/gis','gis-type-catalog':'/gis/type/catalog',tasks:'/task','mission-plan':'/mission/plan',devices:'/device',data:'/data/list',production:'/production',magmap:'/magmap',monitor:'/monitor',replay:'/replay',gateway:'/gateway',alerts:'/alerts',audit:'/audit',api:'/api',system:'/system',ops:'/ops',algo:'/algo',python:'/python',datasource:'/datasource',gaps:'/gaps',curves:'/curves'};
    if(pathMap[view]) setHashRoute(pathMap[view]);
  }
  const root=window.__MAG_VUE_HOST__&&document.querySelector('.mag-vue-host')||document;
  root.querySelectorAll('.view').forEach(v=>v.classList.toggle('active',v.id==='view-'+view));
  buildNav();
  const names={dashboard:'工作台',gis:'GIS 资源管理','gis-type-catalog':'GIS 类型字典',tasks:'飞行任务','mission-plan':'航线规划',devices:'终端管控',data:'数据中心',curves:'数据曲线',production:'磁图生产',magmap:'磁图产品库',monitor:'实时监控',replay:'数据回放',gateway:'通信网关',alerts:'告警中心',audit:'审计中心',api:'接口管理',system:'系统管理',ops:'运维中心',algo:'分析算法',python:'算法调度',datasource:'数据源管理',gaps:'需求对照'};
  $('breadcrumb').textContent=names[view]||view;
  if(typeof applyI18n==='function') applyI18n();
  updateHeaderBtn();
  onViewEnter(view);
}
function updateHeaderBtn(){
  const btn=$('headerAction');
  const role=ROLES[state.roleIdx].role;
  if(state.view==='mission-plan'&&['任务规划员','系统管理员'].includes(role)){ btn.textContent='提交审核'; btn.className='btn btn-sm btn-primary'; btn.style.display=''; return; }
  if(state.view==='tasks'&&['任务规划员','系统管理员'].includes(role)){ btn.textContent='+ 新建任务'; btn.className='btn btn-sm btn-primary'; btn.style.display=''; }
  else if(state.view==='devices'&&['飞行操作员','系统管理员'].includes(role)){ btn.textContent='+ 注册设备'; btn.className='btn btn-sm btn-primary'; btn.style.display=''; }
  else if(state.view==='gis'&&['任务规划员','系统管理员'].includes(role)){ btn.textContent='+ 新建对象'; btn.className='btn btn-sm btn-primary'; btn.style.display=''; }
  else { btn.style.display='none'; }
}
function onViewEnter(v){
  if(v!=='gis'&&typeof stopRoutePreview==='function') stopRoutePreview(true);
  if(v==='monitor'){
    if(typeof WebSocketBus==='object') WebSocketBus.connect();
    startMonitor(); renderMonitorDevs(); window.drawMap?.('monitorMap',{trajectory:true,devices:true,animate:true});
    if(typeof syncMapViewMode==='function'&&typeof getMapViewMode==='function'&&getMapViewMode('monitorMap')==='3d') syncMapViewMode('monitorMap');
    else if(typeof ensureMapViewSwitch==='function') ensureMapViewSwitch('monitorMap');
  } else {
    if(typeof WebSocketBus==='object') WebSocketBus.disconnect();
    stopMonitor();
  }
  if(v==='gateway'){ startGwStream(); }
  else { stopGwStream(); }
  if(v==='mission-plan'){
    if(typeof renderMissionPlan==='function') renderMissionPlan();
    if(typeof loadBackendPlan==='function') loadBackendPlan(false);
  }
  if(v==='tasks'){
    if(typeof MagApi!=='undefined'&&MagApi.shouldUseBackend()){
      MagApi.loadBackendTasks().then(function(){
        if(typeof patchAlgTasksData==='function') patchAlgTasksData();
        renderTasks();
      });
    }
  }
  if(v==='dashboard'){
    if(typeof MagApi!=='undefined'&&MagApi.shouldUseBackend()){
      MagApi.loadBackendDashboard();
    }else{
      drawDashboardMap();
      if(typeof renderDashCovStats==='function') renderDashCovStats();
    }
    if(typeof getMapViewMode==='function'&&getMapViewMode('dashMap')==='3d'&&typeof syncMapViewMode==='function') syncMapViewMode('dashMap');
    else if(typeof ensureMapViewSwitch==='function') ensureMapViewSwitch('dashMap');
  }
  if(v==='gaps') renderGapChainDemo();
  if(v==='gis-type-catalog'){
    if(typeof MagApi!=='undefined'&&MagApi.loadGisTypeCatalogPage){
      MagApi.loadGisTypeCatalogPage();
    }else if(typeof initGisCatalogPage==='function'){
      initGisCatalogPage();
    }
  }
  if(v==='gis'){
    if(typeof MagApi!=='undefined'&&MagApi.loadBackendGis){
      MagApi.loadBackendGis();
    }else{
      if(typeof initGisTypeCatalog==='function') initGisTypeCatalog();
      syncGisViewMode(); renderGisTree();
    }
  }
  if(v==='devices'){
    if(typeof MagApi!=='undefined'&&MagApi.loadBackendDevices){
      MagApi.loadBackendDevices();
    }else{
      renderDevices();
      renderDevDetail();
    }
  }
  var pageBackViews=['data','curves','production','magmap','algo','python','datasource','replay','gateway','alerts','audit','api','ops','system','gaps','monitor'];
  if(pageBackViews.indexOf(v)>=0){
    if(typeof MagApi!=='undefined'&&MagApi.loadPageBootstrap){
      MagApi.loadPageBootstrap(v);
    }else{
      if(v==='data') renderDataResults();
      if(v==='curves') renderCurves();
      if(v==='production') renderProduction();
      if(v==='magmap') renderMagTable();
      if(v==='algo'&&typeof renderAlgoCenter==='function') renderAlgoCenter();
      if(v==='python'&&typeof renderPythonView==='function') renderPythonView();
      if(v==='datasource'&&typeof renderDatasource==='function') renderDatasource();
      if(v==='replay'){ drawReplayCharts(); drawGnssReplayChart(); renderReplayTracks(); }
      if(v==='gateway') renderGateway();
      if(v==='alerts') renderAlerts();
      if(v==='audit') renderAudit();
      if(v==='api') renderApi('rest');
      if(v==='ops') renderOps();
      if(v==='system') renderSystem();
      if(v==='gaps'){ if(typeof renderGapChecklist==='function') renderGapChecklist('all'); if(typeof renderRouteIndex==='function') renderRouteIndex(); }
      if(v==='monitor'){ renderMonitorDevs(); drawMap?.('monitorMap',{trajectory:true,devices:true,animate:true}); }
    }
  }
  if(v==='audit'&&typeof renderAbnormalAlertStream==='function') renderAbnormalAlertStream();
  if(v==='ops'&&state.opsTab==='logs'&&typeof renderOpsAlt==='function') renderOpsAlt('logs');
  if(v==='alerts'&&typeof WebSocketBus==='object') WebSocketBus.connect();
}

// ========== 地图（OpenLayers · map-ol.js）==========
// drawMap 由 map-ol.js 提供并挂载至 window.drawMap

// ========== 渲染 ==========
function drawDashboardMap(){
  drawMap('dashMap',{
    coverage:true,
    showRoutes:true,
    trajectory:true,
    devices:true,
    clickable:true,
    showConflict:true,
  });
}
window.drawDashboardMap=drawDashboardMap;

function getDashboardQuickLinks(){
  const role=ROLES[state.roleIdx].role;
  const links=[];
  const push=(label,view,fn)=>links.push({label,view,fn});
  if(['任务规划员','系统管理员'].includes(role)){
    push('新建任务','tasks',()=>openDrawer('create'));
    push('航线规划','mission-plan');
    push('GIS 资源','gis');
  }
  if(['任务审核员','系统管理员'].includes(role)){
    push('待审核','tasks',()=>{ state.taskStatusFilter='待审核'; state.taskTypeTab='all'; renderTasks(); });
    push('审计中心','audit');
  }
  if(['飞行操作员','系统管理员'].includes(role)){
    push('实时监控','monitor');
    push('终端管控','devices');
    push('通信网关','gateway');
  }
  if(['数据分析工程师','系统管理员'].includes(role)){
    push('磁图生产','production');
    push('分析算法','algo');
    push('算法调度','python');
    push('数据曲线','curves');
  }
  if(role==='系统管理员'){
    push('链路体验','gaps',()=>renderGapChainDemo());
    push('运维中心','ops');
  }
  return links;
}

function renderDashAlerts(){
  const el=$('dashAlerts'); if(!el) return;
  const list=filterByProject(ALERTS).filter(a=>!a.resolved).slice(0,4);
  if(!list.length){
    el.innerHTML='<p class="empty-tip" style="padding:12px;font-size:11px">暂无未处理告警</p>';
    return;
  }
  const lvColor={严重:'var(--red)',警告:'var(--yellow)',信息:'var(--muted)'};
  el.innerHTML=list.map(a=>`<div class="dash-alert-item" data-aid="${a.id}">
    <span class="lv" style="color:${lvColor[a.level]||'var(--muted)'}">${a.level}</span>${a.msg}
    <span class="tm">${a.time}${a.dev&&a.dev!=='—'?' · '+a.dev:''}</span></div>`).join('');
  el.querySelectorAll('.dash-alert-item').forEach(item=>{
    item.addEventListener('click',()=>switchView('alerts'));
  });
}

function renderDashQuickLinks(){
  const el=$('dashQuickLinks'); if(!el) return;
  const links=getDashboardQuickLinks();
  el.innerHTML=links.map((l,i)=>`<button type="button" class="btn btn-sm" data-qi="${i}">${l.label}</button>`).join('');
  el.querySelectorAll('[data-qi]').forEach(btn=>{
    btn.addEventListener('click',()=>{
      const l=links[+btn.dataset.qi];
      if(l.fn) l.fn();
      if(l.view) switchView(l.view);
    });
  });
}

function renderDashboard(){
  const devs=filterByProject(DEVICES);
  const tasks=filterByProject(TASKS);
  const alerts=filterByProject(ALERTS).filter(a=>!a.resolved);
  const kpi=typeof window.DASHBOARD_KPI!=='undefined'&&window.DASHBOARD_KPI?window.DASHBOARD_KPI:null;
  const online=kpi&&kpi.onlineDevices!=null?kpi.onlineDevices:devs.filter(d=>isDevConnected(d.smState)).length;
  const running=kpi&&kpi.executingMissions!=null?kpi.executingMissions:tasks.filter(t=>t.status==='执行中').length;
  const pending=kpi&&kpi.pendingReview!=null?kpi.pendingReview:tasks.filter(t=>t.status==='待审核').length;
  const openAlarms=kpi&&kpi.openAlarms!=null?kpi.openAlarms:alerts.length;
  const proj=PROJECTS.find(p=>p.id===state.projectId);
  const sub=$('dashMapSubtitle');
  if(sub) sub.textContent=proj?(proj.name+' · 覆盖/航线/轨迹/终端一图叠加 · 可点击'):'';
  $('dashKpi').innerHTML=[
    {label:'在线终端',val:online,sub:`共 ${devs.length} 台`,cls:'green',go:'devices'},
    {label:'执行中任务',val:running,sub:'建图 '+tasks.filter(t=>t.status==='执行中'&&t.type==='建图').length+' · GNSS '+tasks.filter(t=>t.status==='执行中'&&t.type==='GNSS').length+' · 标定 '+tasks.filter(t=>t.status==='执行中'&&t.type==='标定').length,cls:'accent',go:'tasks',filter:'执行中'},
    {label:'待审核',val:pending,sub:'需审核员处理',cls:'yellow',go:'tasks',filter:'待审核'},
    {label:'未处理告警',val:openAlarms,sub:alerts.filter(a=>a.level==='严重').length+' 严重',cls:'red',go:'alerts'},
  ].map(k=>`<div class="kpi" data-go="${k.go}"${k.filter?` data-filter="${k.filter}"`:''}><div class="label">${k.label}</div><div class="value ${k.cls}">${k.val}</div><div class="sub">${k.sub}</div></div>`).join('');
  $('dashKpi').querySelectorAll('.kpi').forEach(k=>k.addEventListener('click',()=>{
    if(k.dataset.filter){
      state.taskStatusFilter=k.dataset.filter;
      state.taskTypeTab='all';
      renderTasks();
    }else state.taskStatusFilter='';
    switchView(k.dataset.go);
  }));
  $('todoList').innerHTML=state.todos.map((t,i)=>`<div class="todo-item${t.done?' done':''}" data-i="${i}"><span class="todo-dot" style="background:${t.color}"></span>${t.text}</div>`).join('');
  $('todoList').querySelectorAll('.todo-item').forEach(el=>el.addEventListener('click',()=>{
    const t=state.todos[+el.dataset.i]; if(t.done) return; t.action(); t.done=true; renderDashboard(); toast('待办已完成');
  }));
  if(typeof renderDashCovStats==='function') renderDashCovStats();
  renderDashAlerts();
  renderDashQuickLinks();
  drawDashChart();
  if(state.view==='dashboard') drawDashboardMap();
}

function renderGapChainDemo(){
  const el=$('gapChainDemo'); if(!el) return;
  el.innerHTML=`<div class="chain-demo-panel">
    <div class="chain-demo-title">链路体验 · 逐步演示 <span style="font-weight:400;font-size:10px;color:var(--muted)">自动切换角色</span></div>
    <div class="chain-demo-steps">
      <button class="btn btn-sm chain-step" data-chain="1"><b>①</b> 航线规划提交</button>
      <button class="btn btn-sm chain-step" data-chain="2"><b>②</b> 算法分片/质量</button>
      <button class="btn btn-sm chain-step" data-chain="3"><b>③</b> 审计模拟篡改</button>
      <button class="btn btn-sm chain-step" data-chain="4"><b>④</b> 3D回放+视觉帧</button>
      <button class="btn btn-sm chain-step" data-chain="5"><b>⑤</b> 标定→拒止导航</button>
    </div>
    <p class="chain-demo-hint" id="chainDemoHint">登录选「系统管理员」可一次看全；②③ 需对应角色权限。</p>
  </div>`;
  el.querySelectorAll('[data-chain]').forEach(btn=>btn.addEventListener('click',()=>{
    if(typeof goChainStep==='function') goChainStep(+btn.dataset.chain);
  }));
}
window.renderGapChainDemo=renderGapChainDemo;
function renderTasks(){
  let list=filterByProject(TASKS).slice();
  if(state.taskTypeTab!=='all') list=list.filter(t=>t.type===state.taskTypeTab);
  if(state.taskStatusFilter) list=list.filter(t=>t.status===state.taskStatusFilter);
  $('taskTable').innerHTML=list.map(t=>`<tr data-id="${t.id}" class="${state.selectedTask===t.id?'selected':''}">
    <td style="font-family:Consolas">${t.id}</td><td>${t.type}</td><td>${t.name}</td>
    <td><span class="tag ${STATUS_TAG[t.status]||'tag-draft'}">${smLabel(t.smState)}</span></td><td>${t.dev}</td>
    <td>${t.progress>0?`<div class="progress-bar"><div class="progress-fill ${t.progress===100?'green':'accent'}" style="width:${t.progress}%"></div></div> ${t.progress}%`:'—'}</td>
    <td>${t.time}</td>
    <td>${getTaskActions(t)}</td></tr>`).join('')||'<tr><td colspan="8" class="empty-tip">无匹配任务</td></tr>';
  $('taskTable').querySelectorAll('tr[data-id]').forEach(tr=>{
    tr.addEventListener('click',()=>{ state.selectedTask=tr.dataset.id; renderTasks(); openTaskDetail(tr.dataset.id); });
  });
  $('taskTable').querySelectorAll('[data-act]').forEach(btn=>btn.addEventListener('click',e=>{
    e.stopPropagation(); handleTaskAction(btn.dataset.act, btn.dataset.id);
  }));
  // update tab counts
  document.querySelectorAll('#taskTabs .tab').forEach(tab=>{
    const tp=tab.dataset.type;
    const all=filterByProject(TASKS);
    const cnt=tp==='all'?all.length:all.filter(t=>t.type===tp).length;
    tab.textContent=(tp==='all'?'全部 ('+cnt+')':typeof taskTypeLabel==='function'?taskTypeLabel(tp)+' ('+cnt+')':tp+' ('+cnt+')');
  });
}
function canUseMissionBackend(t){
  return typeof MagApi!=='undefined'&&MagApi.shouldUseBackend&&MagApi.shouldUseBackend()&&t&&t._backendId!=null;
}
function getTaskActions(t){
  const role=ROLES[state.roleIdx].role;
  let btns=`<button class="btn btn-sm" data-act="detail" data-id="${t.id}">详情</button>`;
  if(t.smState==='PENDING_REVIEW'&&['任务审核员','系统管理员'].includes(role))
    btns+=` <button class="btn btn-sm btn-primary" data-act="approve" data-id="${t.id}">通过</button> <button class="btn btn-sm btn-danger" data-act="reject" data-id="${t.id}">驳回</button>`;
  if(t.smState==='APPROVED'&&['任务审核员','系统管理员'].includes(role))
    btns+=` <button class="btn btn-sm btn-primary" data-act="publish" data-id="${t.id}">发布</button>`;
  if(t.smState==='PUBLISHED'&&['任务规划员','系统管理员'].includes(role))
    btns+=` <button class="btn btn-sm btn-primary" data-act="dispatch" data-id="${t.id}">分发</button>`;
  if(t.smState==='EXECUTING'){
    btns+=` <button class="btn btn-sm" data-act="monitor" data-id="${t.id}">监控</button>`;
    if(['飞行操作员','系统管理员'].includes(role))
      btns+=` <button class="btn btn-sm" data-act="pause" data-id="${t.id}">暂停</button> <button class="btn btn-sm btn-danger" data-act="cancel" data-id="${t.id}">取消</button>`;
  }
  if(t.smState==='PAUSED'&&['飞行操作员','系统管理员'].includes(role))
    btns+=` <button class="btn btn-sm btn-primary" data-act="resume" data-id="${t.id}">恢复</button>`;
  if(t.smState==='FAILED') btns+=` <button class="btn btn-sm btn-primary" data-act="retry" data-id="${t.id}">重试</button>`;
  if(t.smState==='COMPLETED') btns+=` <button class="btn btn-sm" data-act="collect" data-id="${t.id}">回收</button>`;
  return btns;
}
function handleTaskAction(act,id){
  const t=TASKS.find(x=>x.id===id);
  if(act==='detail') openTaskDetail(id);
  else if(act==='approve') openModal('approve',id);
  else if(act==='reject') openModal('reject',id);
  else if(act==='publish'){
    const c=typeof checkRouteNfzConflict==='function'?checkRouteNfzConflict():{hasConflict:false};
    if(c.hasConflict){ openModal('conflictBlock',id); return; }
    if(t.type==='GNSS'&&typeof validateGnssPublish==='function'){
      const v=validateGnssPublish(t,t.dev);
      if(!v.ok){ toast(v.msg,'err'); return; }
    }
    if(t.type==='标定'&&typeof validateCalibPublish==='function'){
      const v=validateCalibPublish(t);
      if(!v.ok){ toast(v.msg,'err'); return; }
    }
    if(canUseMissionBackend(t)){
      MagApi.publishMission(t).then(function(){ toast('任务已发布'); addAudit('任务发布',ROLES[state.roleIdx].name,id); })
        .catch(function(e){ toast('发布失败：'+e.message,'err'); });
      return;
    }
    t.smState='PUBLISHED'; t.status='已发布'; toast('任务已发布'); addAudit('任务发布',ROLES[state.roleIdx].name,id); renderTasks();
  }
  else if(act==='dispatch') openModal('dispatch',id);
  else if(act==='monitor'){ switchView('monitor'); selectMonitorDev(t.dev); }
  else if(act==='pause'){
    if(canUseMissionBackend(t)){
      MagApi.pauseMission(t).then(function(){ toast('任务已暂停'); }).catch(function(e){ toast('暂停失败：'+e.message,'err'); });
      return;
    }
    t.smState='PAUSED'; t.status='已暂停'; toast('任务已暂停'); renderTasks();
  }
  else if(act==='resume'){
    if(canUseMissionBackend(t)){
      MagApi.resumeMission(t).then(function(){ toast('任务已恢复'); }).catch(function(e){ toast('恢复失败：'+e.message,'err'); });
      return;
    }
    t.smState='EXECUTING'; t.status='执行中'; toast('任务已恢复'); renderTasks();
  }
  else if(act==='cancel') openModal('cancel',id);
  else if(act==='retry'){ t.smState='EXECUTING'; t.status='执行中'; t.progress=0; toast('任务已重新启动'); renderTasks(); renderDashboard(); }
  else if(act==='collect'){
    t.smState='COLLECTING'; t.status='回收中';
    if(t.type==='标定') toast('触发 Python calib_solve…');
    else toast('开始结果回收');
    setTimeout(()=>{
      t.smState='ARCHIVED'; t.status='已归档';
      if(t.type==='标定'&&typeof CALIB_COEFFS!=='undefined'){
        CALIB_COEFFS.unshift({id:'CC-'+Date.now(),deviceId:t.dev||'UAV-005',version:'CAL-v1.0.draft',status:'PENDING_REVIEW',method:t.calibMethod||'multi_heading',residualRms:38,maxResidual:46,validTo:'2026-12-09',missionId:t.id,projectId:t.projectId});
        toast('标定解算完成 · 系数待确认 (SM-5 DRAFT)','warn');
      } else toast('任务已归档');
      renderTasks();
    },2000);
    renderTasks();
  }
}
function renderDevices(){
  const devs=filterByProject(DEVICES);
  $('devKpi').innerHTML=[
    {l:'注册总数',v:devs.length,c:'accent'},{l:'在线',v:devs.filter(d=>isDevConnected(d.smState)).length,c:'green'},
    {l:'执行任务',v:devs.filter(d=>d.smState==='BUSY').length,c:'accent'},{l:'升级/故障',v:devs.filter(d=>['UPDATING','FAULT'].includes(d.smState)).length,c:'yellow'},
    {l:'告警',v:filterByProject(ALERTS).filter(a=>a.dev&&a.dev!=='—'&&!a.resolved).length,c:'red'},
  ].map(k=>`<div class="kpi"><div class="label">${k.l}</div><div class="value ${k.c}">${k.v}</div></div>`).join('');
  $('devTable').innerHTML=devs.map(d=>`<tr data-id="${d.id}" class="${state.selectedDev===d.id?'selected':''}${d.smState==='RETIRED'?' retired-row':''}">
    <td style="font-family:Consolas">${d.id}</td><td>${d.model}</td>
    <td><span class="tag ${SM2_TAG[d.smState]||'tag-offline'}">${sm2Label(d.smState)}</span></td>
    <td>${d.battery!=null?d.battery+'%':'—'}</td><td>${d.task}</td><td>${d.map}</td><td>${d.fw}</td></tr>`).join('');
  $('devTable').querySelectorAll('tr').forEach(tr=>tr.addEventListener('click',()=>{ state.selectedDev=tr.dataset.id; renderDevices(); renderDevDetail(); }));
}
function renderDevDetail(){
  const d=filterByProject(DEVICES).find(x=>x.id===state.selectedDev)||filterByProject(DEVICES)[0];
  if(!d){ $('devDetail').innerHTML='<p class="empty-tip">当前项目无设备</p>'; return; }
  state.selectedDev=d.id;
  $('devDetailName').textContent=d.id;
  const idx=sm2Idx(d.smState);
  $('devDetail').innerHTML=`
    <div class="stat-row"><span class="k">状态 (SM-2)</span><span class="tag ${SM2_TAG[d.smState]||'tag-offline'}">${sm2Label(d.smState)}</span></div>
    <div class="stat-row"><span class="k">最近心跳</span><span>${isDevConnected(d.smState)?'3 秒前':'—'}</span></div>
    <div class="stat-row"><span class="k">信号质量</span><span>${d.signal?d.signal+' dBm':'—'}</span></div>
    <div class="stat-row"><span class="k">电量</span><span>${d.battery!=null?`<div class="progress-bar" style="width:80px;display:inline-block;vertical-align:middle;margin-right:6px"><div class="progress-fill ${d.battery<30?'red':'green'}" style="width:${d.battery}%"></div></div>${d.battery}%`:'—'}</span></div>
    <div class="stat-row"><span class="k">证书</span><span style="color:${d.cert.includes('有效')?'var(--green)':'var(--muted)'}">${d.cert}</span></div>
    <div class="stat-row"><span class="k">磁图版本</span><span>${d.map}</span></div>
    <div class="stat-row"><span class="k">固件版本</span><span>${d.fw}</span></div>
    <div style="margin:12px 0"><div style="font-size:11px;color:var(--muted);margin-bottom:6px">8 态状态机 SM-2</div>
      <div class="state-flow">${SM2_STATES.map((s,i)=>`<span class="state-node${s.key===d.smState?' current':i<idx?' passed':''}" title="${s.key}">${s.label}</span>`).join('')}</div></div>
    <div style="margin-top:14px;display:flex;gap:8px;flex-wrap:wrap">
      <button class="btn btn-sm" id="cfgDevBtn" ${d.smState==='RETIRED'?'disabled':''}>参数配置</button>
      <button class="btn btn-sm btn-primary" id="otaDevBtn" ${d.smState==='RETIRED'||d.smState==='UPDATING'?'disabled':''}>OTA 升级</button>
      ${isDevConnected(d.smState)&&d.smState!=='BUSY'?`<button class="btn btn-sm" id="bindTaskBtn">绑定任务</button>`:''}
      ${d.smState==='FAULT'?`<button class="btn btn-sm btn-primary" id="recoverDevBtn">故障恢复</button>`:''}
    </div>
    <div class="ota-progress" id="otaProgress"><div class="stat-row"><span class="k">OTA 进度</span><span id="otaPct">0%</span></div><div class="progress-bar"><div class="progress-fill accent" id="otaBar" style="width:0%"></div></div></div>`;
  $('cfgDevBtn')?.addEventListener('click',()=>openModal('config',d.id));
  $('otaDevBtn')?.addEventListener('click',()=>openModal('ota',d.id));
  $('bindTaskBtn')?.addEventListener('click',()=>{ switchView('tasks'); openDrawer('create'); });
  $('recoverDevBtn')?.addEventListener('click',()=>{
    d.smState='ONLINE';
    toast('故障已恢复，设备回到在线');
    if(typeof MagApi!=='undefined'&&MagApi.shouldUseBackend&&MagApi.shouldUseBackend()&&d._backendId!=null){
      MagApi.updateDevice({id:d._backendId,onlineStatus:'ONLINE'})
        .then(()=>MagApi.loadBackendDevices())
        .catch(e=>toast('状态同步失败：'+e.message,'warn'));
      return;
    }
    renderDevices(); renderDevDetail();
  });
}
function syncGisViewMode(){
  const editable=typeof canWriteSpatial==='function'?canWriteSpatial():true;
  const is3d=state.gisViewMode==='3d';
  if(is3d&&!state._gisWas3d) state.gisTerrain=true;
  state._gisWas3d=is3d;
  $('gisView2d')?.classList.toggle('active',!is3d);
  $('gisView3d')?.classList.toggle('active',is3d);
  $('gisLayerBar').style.display='flex';
  $('gisBasemapBtn').style.display=is3d?'inline-block':'none';
  $('gisTerrainBtn').style.display=is3d?'inline-block':'none';
  $('gisBuildingWhiteBtn').style.display=is3d?'inline-block':'none';
  $('gisBuildingOpacityWrap')?.style.setProperty('display', is3d ? 'inline-flex' : 'none');
  $('gisTerrainBtn')?.classList.toggle('active',state.gisTerrain!==false);
  $('gisBuildingWhiteBtn')?.classList.toggle('active',!!state.gisBuildingWhite);
  const opSl=$('gisBuildingOpacity');
  if(opSl) opSl.value=Math.round((state.gisBuildingOpacity??0.75)*100);
  $('gisBuildingOpacityVal')&&( $('gisBuildingOpacityVal').textContent=Math.round((state.gisBuildingOpacity??0.75)*100)+'%');
  $('gisWmsToggle')?.closest('.map-layer-opt')?.style.setProperty('display', is3d ? 'none' : 'flex');
  $('gisWmtsToggle')?.closest('.map-layer-opt')?.style.setProperty('display', is3d ? 'none' : 'flex');
  const draw2d=function(){
    if(typeof showCesiumMap==='function') showCesiumMap('gisMap',false);
    drawMap('gisMap',{editable:editable,showConflict:true});
    if(typeof setMapOverlay==='function'){
      setMapOverlay('gisMap','wms',state.mapOverlays.wms);
      setMapOverlay('gisMap','wmts',state.mapOverlays.wmts);
    }
  };
  if(is3d){
    if(typeof waitForMapContainerSize==='function'){
      waitForMapContainerSize('gisMap').then(function(){
        if(typeof showCesiumMap==='function') showCesiumMap('gisMap',true);
        if(typeof applyCesiumTerrainFor==='function') applyCesiumTerrainFor('gisMap',state.gisTerrain!==false);
      });
    }else{
      if(typeof showCesiumMap==='function') showCesiumMap('gisMap',true);
      if(typeof applyCesiumTerrainFor==='function') applyCesiumTerrainFor('gisMap',state.gisTerrain!==false);
    }
  }else if(typeof waitForMapContainerSize==='function'){
    waitForMapContainerSize('gisMap').then(draw2d);
  }else{
    requestAnimationFrame(function(){ requestAnimationFrame(draw2d); });
  }
  if(typeof syncRoutePreviewView==='function'&&state.routePreview?.active) syncRoutePreviewView();
}
function renderGisTree(){
  if(typeof renderGisHierarchyTree==='function'){ renderGisHierarchyTree(); return; }
  if(typeof canReadSpatial==='function'&&!canReadSpatial()){
    $('gisTree').innerHTML='<p class="empty-tip" style="padding:12px;color:var(--red)">⛔ 当前角色对该项目无空间读取权限 (FR-1.6)</p>';
    renderGisProps(); return;
  }
  const objs=typeof filterGisObjects==='function'?filterGisObjects():filterByProject(GIS_OBJECTS);
  const q=(state.gisSearch||'').trim().toLowerCase();
  const filtered=q?objs.filter(o=>o.name.toLowerCase().includes(q)||o.type.includes(q)||(o.objType||'').includes(q)):objs;
  $('gisTree').innerHTML=(filtered.length?filtered:[]).map((o)=>{
    const i=objs.indexOf(o);
    const hit=state.gisQueryHits&&state.gisQueryHits.includes(o.id);
    const op=o.opacity!=null?o.opacity:1;
    return `<div class="tree-item${state.selectedGis===i?' active':''}${hit?' query-hit':''}" data-i="${i}">
    <input type="checkbox" ${o.checked?'checked':''} data-i="${i}">
    <span style="color:${o.color}">■</span>
    <span class="tree-label">${o.type}: ${o.name}</span>
    <input type="range" class="tree-opacity" min="0.1" max="1" step="0.05" value="${op}" data-i="${i}" title="透明度">
    </div>`;
  }).join('')||'<p class="empty-tip" style="padding:12px">无匹配对象</p>';
  $('gisTree').querySelectorAll('.tree-item').forEach(el=>{
    el.addEventListener('click',e=>{
      if(e.target.type==='checkbox'||e.target.classList.contains('tree-opacity')) return;
      state.selectedGis=+el.dataset.i; state.gisDrawTarget='selected'; renderGisProps(); renderGisTree(); syncGisViewMode();
    });
  });
  $('gisTree').querySelectorAll('input[type=checkbox]').forEach(cb=>cb.addEventListener('change',e=>{
    e.stopPropagation();
    const i=+cb.dataset.i;
    const o=objs[i];
    if(o){ o.checked=cb.checked; toast((cb.checked?'显示':'隐藏')+'图层：'+o.name); }
    syncGisViewMode();
  }));
  $('gisTree').querySelectorAll('.tree-opacity').forEach(sl=>sl.addEventListener('input',e=>{
    e.stopPropagation();
    const i=+sl.dataset.i;
    const o=objs[i];
    if(o){ o.opacity=parseFloat(sl.value); syncGisViewMode(); }
  }));
  updateGisAclBadge();
  bindGisPropTabs();
  renderGisProps();
}
function updateGisAclBadge(){
  const el=$('gisAclBadge'); if(!el||typeof getSpatialAccess!=='function') return;
  const access=getSpatialAccess();
  const labels={none:'无权限',read:'只读',write:'读写',admin:'管理'};
  const tags={none:'tag-fail',read:'tag-pending',write:'tag-done',admin:'tag-online'};
  el.textContent=labels[access]||access;
  el.className='tag '+(tags[access]||'tag-pending');
}
function bindGisPropTabs(){
  $('gisPropTabs')?.querySelectorAll('.tab').forEach(tab=>{
    tab.classList.toggle('active',tab.dataset.gtab===state.gisPropTab);
    tab.onclick=()=>{ state.gisPropTab=tab.dataset.gtab; bindGisPropTabs(); renderGisProps(); };
  });
}
function renderGisProps(){
  updateGisAclBadge();
  if(typeof canReadSpatial==='function'&&!canReadSpatial()){
    $('gisProps').innerHTML=typeof renderGisAclPanel==='function'?renderGisAclPanel():'<p class="empty-tip">无空间权限</p>';
    return;
  }
  if(state.gisPropTab==='acl'){
    $('gisProps').innerHTML=typeof renderGisAclPanel==='function'?renderGisAclPanel():'';
    return;
  }
  const objs=typeof filterGisObjects==='function'?filterGisObjects():filterByProject(GIS_OBJECTS);
  let o=state.selectedGisId?objs.find(x=>x.id===state.selectedGisId):null;
  if(!o) o=objs[state.selectedGis]||objs[0];
  if(!o){ $('gisProps').innerHTML='<p class="empty-tip">当前项目无空间对象</p>'; return; }
  state.selectedGisId=o.id;
  state.selectedExpAreaId=o.expAreaId||state.selectedExpAreaId;
  if(o.expAreaId) state.selectedGeoNodeId=o.expAreaId;
  const areaCrumb=typeof getExpAreaBreadcrumb==='function'&&o.expAreaId
    ? getExpAreaBreadcrumb(o.expAreaId).map(c=>c.name).join(' / '):'—';
  const writable=typeof canWriteSpatial==='function'?canWriteSpatial():true;
  if(state.gisPropTab==='versions'){
    const renderVerPanel=function(){
      $('gisProps').innerHTML=typeof renderGisVersionPanel==='function'?renderGisVersionPanel(o):'';
      if(typeof bindGisVersionEvents==='function') bindGisVersionEvents(o);
    };
    if(typeof MagApi!=='undefined'&&MagApi.shouldUseBackend&&MagApi.shouldUseBackend()&&o._backendId){
      $('gisProps').innerHTML='<p class="empty-tip">加载版本历史…</p>';
      MagApi.fetchSpatialAudits(o._backendId).then(function(audits){
        if(typeof MagApi.applySpatialAuditsToVersions==='function') MagApi.applySpatialAuditsToVersions(o.id, audits);
        renderVerPanel();
      }).catch(function(){ renderVerPanel(); });
    }else{
      renderVerPanel();
    }
    return;
  }
  const formHtml=typeof buildGisPropsForm==='function'?buildGisPropsForm(o):`<div class="form-group"><label>编辑名称</label><input id="gisEditName" value="${o.name}"></div>`;
  $('gisProps').innerHTML=`
    <div class="stat-row"><span class="k">行政区划</span><span style="font-size:11px;color:var(--accent)">${areaCrumb}</span></div>
    <div class="stat-row"><span class="k">类型</span><span>${o.type}</span></div>
    <div class="stat-row"><span class="k">对象类</span><span style="font-family:Consolas;font-size:11px">${o.objType||'—'}</span></div>
    ${typeof getGisCategoryForObjType==='function'&&getGisCategoryForObjType(o.objType)?'<div class="stat-row"><span class="k">资源大类</span><span style="font-size:11px;color:var(--accent)">'+getGisCategoryForObjType(o.objType).name+'</span></div>':''}
    ${o.validFrom||o.validTo?'<div class="stat-row"><span class="k">生效时段</span><span style="font-size:11px">'+(o.validFrom||'—')+' ~ '+(o.validTo||'—')+(typeof isGisZoneActive==='function'?(isGisZoneActive(o)?' · <span style="color:var(--green)">生效中</span>':' · <span style="color:var(--muted)">未生效</span>'):'')+'</span></div>':''}
    ${o.dataClass?'<div class="stat-row"><span class="k">数据密级</span><span class="tag tag-pending">'+o.dataClass+'</span></div>':''}
    <div class="stat-row"><span class="k">坐标摘要</span><span id="gisCoordsVal">${o.coords}</span></div>
    <div class="stat-row"><span class="k">坐标系</span><span>EPSG:4326</span></div>
    <div class="stat-row"><span class="k">创建人</span><span>${o.creator}</span></div>
    <div class="stat-row"><span class="k">更新时间</span><span>${o.updated}</span></div>
    <div class="stat-row"><span class="k">版本</span><span>v${(typeof getGisVersions==='function'?getGisVersions(o.id)[0]?.version:null)||1}</span></div>
    <div class="gis-props-form" style="margin-top:12px;border-top:1px solid var(--border);padding-top:12px">
      <div style="font-size:11px;color:var(--muted);margin-bottom:8px">JSONB 动态属性 (GD-V1 P-3)</div>
      ${formHtml}
    </div>
    <div style="display:flex;gap:8px;margin-top:12px;flex-wrap:wrap">
      <button class="btn btn-sm btn-primary" id="gisSaveBtn" ${writable?'':'disabled'}>保存</button>
      <button class="btn btn-sm" id="gisExportOneBtn">导出 GeoJSON</button>
      <button class="btn btn-sm btn-danger" id="gisDelBtn" ${writable?'':'disabled'}>删除</button>
    </div>
    ${!writable?'<p style="font-size:10px;color:var(--yellow);margin-top:8px">只读权限：不可保存/隐藏</p>':''}`;
  $('gisOpacity')?.addEventListener('input',e=>{
    $('gisOpacityVal').textContent=Math.round(parseFloat(e.target.value)*100)+'%';
  });
  $('gisSaveBtn')?.addEventListener('click',async ()=>{
    if(!writable){ toast('无写权限','warn'); return; }
    if(typeof applyGisPropsFromForm==='function') applyGisPropsFromForm(o);
    else o.name=$('gisEditName').value;
    const useBack=typeof MagApi!=='undefined'&&MagApi.shouldUseBackend&&MagApi.shouldUseBackend();
    if(useBack&&typeof MagApi.saveSpatial==='function'){
      try{
        await MagApi.saveSpatial(o);
        toast('已保存至数据库：'+o.name+' (v'+o.version+')');
        addAudit('编辑空间对象',ROLES[state.roleIdx].name,o.id);
        await MagApi.loadBackendGis();
      }catch(e){ toast('保存失败：'+(e.message||e),'warn'); }
      return;
    }
    if(typeof snapshotGisVersion==='function') snapshotGisVersion(o,'属性/几何保存');
    toast('已保存：'+o.name+'（已创建版本快照）'); renderGisTree(); syncGisViewMode();
    addAudit('编辑空间对象',ROLES[state.roleIdx].name,o.id);
  });
  $('gisExportOneBtn')?.addEventListener('click',()=>{
    const feat=typeof gisToGeoFeature==='function'?gisToGeoFeature(o):null;
    if(!feat) return;
    const blob=new Blob([JSON.stringify({type:'FeatureCollection',features:[feat]},null,2)],{type:'application/geo+json'});
    const a=document.createElement('a'); a.href=URL.createObjectURL(blob); a.download=o.id+'.geojson'; a.click();
    toast('已导出 '+o.id+'.geojson');
  });
  $('gisDelBtn')?.addEventListener('click',async ()=>{
    if(!writable){ toast('无写权限','warn'); return; }
    if(!window.confirm('从数据库删除「'+o.name+'」？删除后地图不再显示。')) return;
    const useBack=typeof MagApi!=='undefined'&&MagApi.shouldUseBackend&&MagApi.shouldUseBackend();
    if(!(useBack&&o._backendId&&typeof MagApi.deleteSpatial==='function')){
      toast('未登录或对象没有库内编号，不能删除','warn');
      return;
    }
    try{
      await MagApi.deleteSpatial(o);
      toast('已从数据库删除 '+o.name,'warn');
      await MagApi.loadBackendGis();
    }catch(e){ toast('删除失败：'+(e.message||e),'warn'); }
  });
}
function renderProduction(){
  const steps=['原始数据','预处理','磁图解算','质量校验','成品入库'];
  $('pipeline').innerHTML=steps.map((s,i)=>{
    const cls=i<state.prodStep?'done':i===state.prodStep?'active':'';
    const line=i<steps.length-1?`<div class="pipe-line ${i<state.prodStep?'done':''}"></div>`:'';
    return `<div class="pipe-step ${cls}"><div class="circle">${i<state.prodStep?'✓':i+1}</div><div class="label">${s}</div></div>${line}`;
  }).join('');
  const pq=PROD_QUEUE.find(p=>p.id==='PROD-0045');
  if(pq) pq.progress=state.prodProgress;
  const queue=filterByProject(PROD_QUEUE);
  $('prodTable').innerHTML=queue.map(p=>`<tr>
    <td style="font-family:Consolas">${p.id}</td><td>${p.src}</td><td>${p.pri}</td><td>${p.node}</td>
    <td><div class="progress-bar"><div class="progress-fill ${p.smState==='FAILED'?'red':p.smState==='SUCCEEDED'?'green':'accent'}" style="width:${p.progress}%"></div></div> ${p.progress}%</td>
    <td><span class="tag ${SM4_TAG[p.smState]||'tag-draft'}">${sm4Label(p.smState)}</span></td>
    <td><button class="btn btn-sm" data-log="${p.id}">日志</button>${p.smState==='FAILED'?` <button class="btn btn-sm btn-primary" data-retry="${p.id}">重试</button>`:''}${['RUNNING','SCHEDULED'].includes(p.smState)?` <button class="btn btn-sm btn-danger" data-abort="${p.id}">终止</button>`:''}</td></tr>`).join('');
  $('prodTable').querySelectorAll('[data-log]').forEach(b=>b.addEventListener('click',()=>toast('打开 '+b.dataset.log+' 日志')));
  $('prodTable').querySelectorAll('[data-retry]').forEach(b=>b.addEventListener('click',()=>{
    const p=PROD_QUEUE.find(x=>x.id===b.dataset.retry);
    const useBack=typeof MagApi!=='undefined'&&MagApi.shouldUseBackend&&MagApi.shouldUseBackend();
    if(useBack&&p&&p._backendId!=null){
      MagApi.retryProdJob(p._backendId).then(()=>MagApi.loadPageBootstrap('production'))
        .then(()=>toast('已进入重试队列 (SM-4 RETRYING)'))
        .catch(e=>toast('重试失败：'+e.message,'warn'));
      return;
    }
    if(p){ p.smState='RETRYING'; p.progress=0; toast('已进入重试队列 (SM-4 RETRYING)'); renderProduction(); }
  }));
  $('prodTable').querySelectorAll('[data-abort]').forEach(b=>b.addEventListener('click',()=>{
    const p=PROD_QUEUE.find(x=>x.id===b.dataset.abort);
    const useBack=typeof MagApi!=='undefined'&&MagApi.shouldUseBackend&&MagApi.shouldUseBackend();
    if(useBack&&p&&p._backendId!=null){
      MagApi.abortProdJob(p._backendId).then(()=>MagApi.loadPageBootstrap('production'))
        .then(()=>toast('任务已终止 (SM-4 ABORTED)','warn'))
        .catch(e=>toast('终止失败：'+e.message,'warn'));
      return;
    }
    if(p){ p.smState='ABORTED'; toast('任务已终止 (SM-4 ABORTED)','warn'); renderProduction(); }
  }));
  const nodes=(typeof PROD_NODES!=='undefined'&&PROD_NODES.length)?PROD_NODES:[{id:'GPU-01',load:state.prodStep>=2?72:15},{id:'GPU-02',load:15},{id:'GPU-03',load:45}];
  $('gpuNodes').innerHTML=nodes.map(n=>{
    const loads=n.load!=null?n.load:15;
    return `<div class="stat-row"><span>${n.id}</span><div style="width:100px;display:inline-block"><div class="progress-bar"><div class="progress-fill ${loads>60?'yellow':'accent'}" style="width:${loads}%"></div></div></div><span style="font-size:10px;color:var(--muted)">${loads}%</span></div>`;
  }).join('');
}
function renderMagTable(){
  const mags=filterByProject(MAG_PRODUCTS);
  $('magTable').innerHTML=mags.map((m,i)=>`<tr data-i="${i}" class="${state.selectedMag===i?'selected':''}">
    <td>${m.id}</td><td>${m.name}</td><td>${m.ver}</td><td>${m.alt}</td><td>${m.res}</td>
    <td style="color:${m.sm3State==='DEPRECATED'?'var(--red)':''}">${m.expire}</td>
    <td><span class="tag ${SM3_TAG[m.sm3State]||'tag-draft'}">${sm3Label(m.sm3State)}</span></td></tr>`).join('');
  $('magTable').querySelectorAll('tr').forEach(tr=>tr.addEventListener('click',()=>{ state.selectedMag=+tr.dataset.i; renderMagTable(); renderMagMeta(); drawMap('coverageMap',{coverage:true}); }));
  renderMagMeta();
}
function renderMagMeta(){
  const mags=filterByProject(MAG_PRODUCTS);
  const m=mags[state.selectedMag]||mags[0];
  if(!m){ $('magMeta').innerHTML='<p class="empty-tip">当前项目无磁图产品</p>'; return; }
  const cov=typeof getCoverageForMag==='function'?getCoverageForMag(m.id):null;
  const idx=typeof sm3Idx==='function'?sm3Idx(m.sm3State):0;
  $('magSelName').textContent=m.ver+' · '+m.alt;
  $('magMeta').innerHTML=`
    <div class="stat-row"><span class="k">覆盖范围</span><span>121.42°E–121.52°E</span></div>
    <div class="stat-row"><span class="k">高度层</span><span>${m.alt}</span></div>
    <div class="stat-row"><span class="k">分辨率</span><span>${m.res}</span></div>
    <div class="stat-row"><span class="k">覆盖率</span><span>${cov?(cov.ratio*100).toFixed(1)+'%':m.coverageRatio+'%'}</span></div>
    <div class="stat-row"><span class="k">不确定度</span><span>σ = ${m.sigma}</span></div>
    <div class="stat-row"><span class="k">有效期</span><span style="color:${m.sm3State==='DEPRECATED'?'var(--red)':'var(--yellow)'}">${m.expire}</span></div>
    <div class="stat-row"><span class="k">漂移修正</span><span>${m.drift}</span></div>
    <div class="stat-row"><span class="k">状态 (SM-3)</span><span class="tag ${SM3_TAG[m.sm3State]||'tag-draft'}">${sm3Label(m.sm3State)}</span></div>
    <div style="margin:12px 0"><div style="font-size:11px;color:var(--muted);margin-bottom:6px">7 态状态机 SM-3</div>
      <div class="state-flow">${SM3_STATES.map((s,i)=>`<span class="state-node${s.key===m.sm3State?' current':i<idx?' passed':''}" title="${s.key}">${s.label}</span>`).join('')}</div></div>
    <div style="margin-top:10px;display:flex;flex-wrap:wrap;gap:6px">
      ${['GRAY','RELEASED','QUALITY_CHECK','PROCESSING'].includes(m.sm3State)?'<button class="btn btn-sm btn-primary" id="magPublishBtn">发布生效</button>':''}
      ${['RELEASED','QUALITY_CHECK','CURRENT','PROCESSING'].includes(m.sm3State)?'<button class="btn btn-sm" id="magGrayBtn">灰度</button>':''}
      ${['CURRENT','GRAY','RELEASED'].includes(m.sm3State)?'<button class="btn btn-sm btn-danger" id="magDeprecateBtn">失效</button>':''}
      ${['CURRENT','GRAY','RELEASED'].includes(m.sm3State)?'<button class="btn btn-sm" id="triggerRetest">发起复测</button>':''}
    </div>`;
  const useBack=typeof MagApi!=='undefined'&&MagApi.shouldUseBackend&&MagApi.shouldUseBackend();
  $('magPublishBtn')?.addEventListener('click',()=>{
    if(!useBack||m._backendId==null){ toast('发布（演示）'); return; }
    MagApi.publishMapProduct(m).then(()=>{ toast('磁图已发布为 CURRENT'); renderMagMeta(); })
      .catch(e=>toast('发布失败：'+e.message,'warn'));
  });
  $('magGrayBtn')?.addEventListener('click',()=>{
    if(!useBack||m._backendId==null){ m.sm3State='GRAY'; toast('已进入灰度'); renderMagMeta(); return; }
    MagApi.grayMapProduct(m).then(()=>{ toast('磁图已进入灰度'); renderMagMeta(); })
      .catch(e=>toast('灰度失败：'+e.message,'warn'));
  });
  $('magDeprecateBtn')?.addEventListener('click',()=>{
    if(!useBack||m._backendId==null){ m.sm3State='DEPRECATED'; toast('已失效','warn'); renderMagMeta(); return; }
    MagApi.deprecateMapProduct(m).then(()=>{ toast('磁图已失效','warn'); renderMagMeta(); })
      .catch(e=>toast('失效失败：'+e.message,'warn'));
  });
  $('triggerRetest')?.addEventListener('click',()=>{
    if(useBack&&m._backendId!=null){
      MagApi.retestMapProduct(m).then(()=>{ toast('已创建复测磁图 PROCESSING'); renderMagMeta(); })
        .catch(e=>toast('复测失败：'+e.message,'warn'));
      return;
    }
    openDrawer('create'); toast('已预填复测任务');
  });
}
function renderAlerts(){
  let list=filterByProject(ALERTS).slice();
  if(state.alertTab==='resolved') list=list.filter(a=>a.resolved);
  else if(state.alertTab!=='all') list=list.filter(a=>a.level===state.alertTab&&!a.resolved);
  else list=list.filter(a=>!a.resolved);
  $('alertList').innerHTML=list.length?list.map(a=>`<div class="alert-item${a.resolved?' resolved':''}" data-id="${a.id}">
    <div style="display:flex;justify-content:space-between"><span class="tag" style="color:${a.level==='严重'?'var(--red)':a.level==='警告'?'var(--yellow)':'var(--accent)'};border-color:currentColor">${a.level}</span><span class="time">${a.time}</span></div>
    <div class="msg">${a.msg}</div>
    ${!a.resolved?`<div style="margin-top:8px;display:flex;gap:6px">
      <button class="btn btn-sm" data-resolve="${a.id}">确认</button>
      <button class="btn btn-sm btn-primary" data-assign="${a.id}">指派</button>
      ${a.dev&&a.dev!=='—'?`<button class="btn btn-sm" data-goto="${a.dev}">查看设备</button>`:''}
    </div>`:'<div style="margin-top:4px;font-size:10px;color:var(--muted)">已处理</div>'}
  </div>`).join(''):'<div class="empty-tip">暂无告警</div>';
  $('alertList').querySelectorAll('[data-resolve]').forEach(b=>b.addEventListener('click',()=>resolveAlert(+b.dataset.resolve)));
  $('alertList').querySelectorAll('[data-assign]').forEach(b=>b.addEventListener('click',()=>{
    const aid=+b.dataset.assign;
    const a=ALERTS.find(x=>x.id===aid);
    const useBack=typeof MagApi!=='undefined'&&MagApi.shouldUseBackend&&MagApi.shouldUseBackend();
    if(useBack&&a&&a._backendId!=null){
      MagApi.assignAlarmBackend(a._backendId,'飞行操作员')
        .then(()=>MagApi.loadPageBootstrap('alerts'))
        .then(()=>{ toast('已指派给飞行操作员'); renderDashboard(); buildNav(); })
        .catch(e=>toast('指派失败：'+e.message,'warn'));
      return;
    }
    resolveAlert(aid); toast('已指派给飞行操作员');
  }));
  $('alertList').querySelectorAll('[data-goto]').forEach(b=>b.addEventListener('click',()=>{ switchView('devices'); state.selectedDev=b.dataset.goto; renderDevices(); renderDevDetail(); }));
  const badge=$('alertBadge'); if(badge) badge.textContent=ALERTS.filter(a=>!a.resolved).length;
}
function resolveAlert(id){
  const a=ALERTS.find(x=>x.id===id);
  const useBack=typeof MagApi!=='undefined'&&MagApi.shouldUseBackend&&MagApi.shouldUseBackend();
  if(useBack&&a&&a._backendId!=null){
    MagApi.resolveAlarmBackend(a._backendId)
      .then(()=>MagApi.loadPageBootstrap('alerts'))
      .then(()=>{ toast('告警已确认'); renderDashboard(); buildNav(); })
      .catch(e=>toast('告警确认失败：'+e.message,'warn'));
    return;
  }
  if(a) a.resolved=true;
  toast('告警已确认'); renderAlerts(); renderDashboard(); buildNav();
}
async function renderDataResults(filter={}){
  if(typeof MagApi!=='undefined'&&MagApi.shouldUseBackend&&MagApi.shouldUseBackend()){
    try{
      await MagApi.loadDataList(filter);
      filter={};
    }catch(e){ console.warn('[MagApi] data/list failed', e); }
  }
  let list=DATA_ALL.slice();
  if(filter.task) list=list.filter(d=>d.task.toLowerCase().includes(filter.task.toLowerCase()));
  if(filter.dev) list=list.filter(d=>d.dev.toLowerCase().includes(filter.dev.toLowerCase()));
  if(filter.type) list=list.filter(d=>d.type===filter.type);
  if(filter.kw) list=list.filter(d=>Object.values(d).some(v=>String(v).toLowerCase().includes(filter.kw.toLowerCase())));
  const total=window.DATA_LIST_TOTAL!=null?window.DATA_LIST_TOTAL:list.length;
  $('dataCount').textContent=total;
  $('dataTable').innerHTML=list.map(d=>`<tr>
    <td style="font-family:Consolas">${d.id}</td><td style="color:var(--mag)">${d.type}</td><td>${d.task}</td><td>${d.dev}</td><td>${d.time}</td><td>${d.size}</td>
    <td style="color:var(--green)">${d.hash}</td><td><button class="btn btn-sm" data-replay="${d.id}">回放</button></td></tr>`).join('')||'<tr><td colspan="8" class="empty-tip">无匹配数据，请调整检索条件</td></tr>';
  $('dataTable').querySelectorAll('[data-replay]').forEach(b=>b.addEventListener('click',e=>{ e.stopPropagation(); switchView('replay'); toast('加载 '+b.dataset.replay+' 回放'); }));
}
function renderMonitorDevs(){
  const online=filterByProject(DEVICES).filter(d=>isDevConnected(d.smState));
  $('monOnlineCnt').textContent=online.length;
  $('monitorDevList').innerHTML=online.map(d=>`<div class="dev-card${d.id===state.selectedDev?' active':''}" data-id="${d.id}"><span style="color:${d.smState==='FAULT'?'var(--red)':d.smState==='BUSY'?'var(--yellow)':'var(--green)'}">●</span> ${d.id} <span class="tag ${SM2_TAG[d.smState]}" style="font-size:9px;margin-left:4px">${sm2Label(d.smState)}</span> <span style="margin-left:auto;font-size:10px;color:var(--muted)">${d.battery!=null?d.battery+'% · ':''}${d.task==='—'?'空闲':d.task}</span></div>`).join('');
  $('monitorDevList').querySelectorAll('.dev-card').forEach(c=>c.addEventListener('click',()=>selectMonitorDev(c.dataset.id)));
}
function selectMonitorDev(id){
  state.selectedDev=id;
  $('monDevId').textContent=id;
  renderMonitorDevs();
  drawMap('monitorMap',{trajectory:true,devices:true,animate:true});
  toast('监控 '+id);
}
function renderSystem(tab='users'){
  const el=$('sysContent');
  if(tab==='users'&&typeof renderUsersWithDisable==='function') renderUsersWithDisable(el);
  else if(tab==='users') {
    const users=(typeof PROTO_SYS_USERS!=='undefined'&&PROTO_SYS_USERS.length)?PROTO_SYS_USERS.map(u=>({name:u.username||u.userName,role:u.role_name||u.roleName,status:u.status,login:u.last_login||u.lastLogin})): [['admin','系统管理员'],['zhanggui','任务规划员'],['lishen','任务审核员'],['wangfei','飞行操作员'],['zhaoalgo','数据分析工程师']].map(u=>({name:u[0],role:u[1],status:'enabled',login:'2026-09-08'}));
    el.innerHTML=`<div class="panel-body no-pad"><table><thead><tr><th>用户名</th><th>角色</th><th>状态</th><th>最后登录</th><th>操作</th></tr></thead><tbody>
    ${users.map(u=>`<tr><td>${u.name}</td><td>${u.role}</td><td><span class="tag tag-online">${u.status==='enabled'?'启用':u.status}</span></td><td>${u.login||'—'}</td><td><button class="btn btn-sm" onclick="toast('编辑用户')">编辑</button></td></tr>`).join('')}
  </tbody></table></div>`;
  }
  else if(tab==='roles') el.innerHTML=`<div class="panel-body no-pad"><table><thead><tr><th>角色</th><th>权限模块</th><th>操作</th></tr></thead><tbody>
    ${ROLES.map(r=>`<tr><td>${r.role}</td><td style="font-size:11px;color:var(--muted)">${r.perms.join(', ')}</td><td><button class="btn btn-sm" onclick="toast('编辑权限')">编辑</button></td></tr>`).join('')}
  </tbody></table></div>`;
  else if(tab==='security'&&typeof renderSecurityBaseline==='function') renderSecurityBaseline(el);
  else el.innerHTML=`<div class="panel-body no-pad"><table><thead><tr><th>时间</th><th>用户</th><th>操作</th><th>对象</th></tr></thead><tbody>
    <tr><td>09:00:12</td><td>zhanggui</td><td>创建任务</td><td>MAP-2026-0312</td></tr>
    <tr><td>09:15:33</td><td>lishen</td><td>审核通过</td><td>MAP-2026-0308</td></tr>
  </tbody></table></div>`;
}
function renderOps(){
  const metrics=(typeof OPS_METRICS!=='undefined'&&OPS_METRICS.length)?OPS_METRICS:[];
  const mVal=(t,d)=>{ const m=metrics.find(x=>(x.metric_type||x.metricType)===t); return m?(m.value+(m.unit==='percent'?'%':(m.unit==='hours'?'h 前':''))):d; };
  $('opsKpi').innerHTML=`<div class="kpi"><div class="label">服务健康</div><div class="value green">${mVal('health','11/12')}</div></div>
    <div class="kpi"><div class="label">CPU 均值</div><div class="value accent">${mVal('cpu','42%')}</div></div>
    <div class="kpi"><div class="label">存储使用</div><div class="value yellow">${mVal('storage','68%')}</div></div>
    <div class="kpi"><div class="label">上次备份</div><div class="value green">${mVal('backup','6h 前')}</div></div>`;
  const svcs=(typeof OPS_SERVICES!=='undefined'&&OPS_SERVICES.length)?OPS_SERVICES:[['device-gateway','异常','1/2','89%'],['ruoyi-admin','正常','2/2','23%'],['mag-processor','正常','3/3','67%'],['postgis','正常','1/1','15%'],['minio','正常','1/1','8%'],['tdengine','正常','1/1','31%']].map(s=>({name:s[0],status:s[1],replicas:s[2],cpu:s[3]}));
  $('svcTable').innerHTML=svcs.map(s=>`<tr>
    <td style="font-family:Consolas">${s.name}</td><td><span class="tag ${s.status==='正常'?'tag-online':'tag-fail'}">${s.status}</span></td><td>${s.replicas}</td><td>${s.cpu}</td><td>—</td>
    <td><button class="btn btn-sm" data-svc="${s.name}">日志</button></td></tr>`).join('');
  $('svcTable').querySelectorAll('[data-svc]').forEach(b=>b.addEventListener('click',()=>toast('查看 '+b.dataset.svc+' 日志')));
  $('deployInfo').innerHTML=`<div class="stat-row"><span class="k">当前版本</span><span>v1.2.0</span></div><div class="stat-row"><span class="k">部署时间</span><span>2026-09-01 14:30</span></div>`;
}

// ========== 图表 ==========
function drawLineChart(canvasId, series, colors, playPos){
  const c=$(canvasId); if(!c) return;
  const ctx=c.getContext('2d');
  const rect=c.parentElement.getBoundingClientRect();
  c.width=rect.width||600; c.height=rect.height||120;
  const w=c.width,h=c.height;
  ctx.clearRect(0,0,w,h);
  for(let i=0;i<5;i++){ctx.strokeStyle='#21262d';ctx.beginPath();ctx.moveTo(0,h*i/4);ctx.lineTo(w,h*i/4);ctx.stroke();}
  const pos=playPos??state.replayPos;
  series.forEach((data,si)=>{
    ctx.strokeStyle=colors[si];ctx.lineWidth=1.5;ctx.beginPath();
    data.forEach((v,i)=>{const x=i/(data.length-1)*w,y=h-v*0.75-15;i?ctx.lineTo(x,y):ctx.moveTo(x,y);});
    ctx.stroke();
  });
  const px=pos*w;
  ctx.strokeStyle='rgba(88,166,255,.5)';ctx.lineWidth=1;ctx.setLineDash([4,4]);
  ctx.beginPath();ctx.moveTo(px,0);ctx.lineTo(px,h);ctx.stroke();ctx.setLineDash([]);
}
function drawDashChart(){
  const bc=window.DASHBOARD_CHART_SERIES;
  if(bc&&bc.telemetry&&bc.telemetry.length){
    const data=bc.telemetry.map(Number);
    const gw=(bc.gateway&&bc.gateway.length)?bc.gateway.map(Number):data.map(v=>v*0.6);
    drawLineChart('dashChart',[data,gw],['#00d4ff','#00e676']);
    return;
  }
  if(typeof MagApi!=='undefined'&&MagApi.shouldUseBackend&&MagApi.shouldUseBackend()){
    drawLineChart('dashChart',[[0.25],[0.15]],['#00d4ff','#00e676']);
    return;
  }
  const seed=state.projectId.length;
  const data=Array.from({length:24},(_,i)=>0.25+((seed+i*7)%10)/30+(i>8&&i<18?0.35:0));
  const gw=Array.from({length:24},(_,i)=>0.15+((seed+i*3)%8)/40+(i>6&&i<20?0.2:0));
  drawLineChart('dashChart',[data,gw],['#00d4ff','#00e676']);
}
function drawReplayCharts(){
  const bc=window.BACKEND_CURVES;
  if(typeof MagApi!=='undefined'&&MagApi.shouldUseBackend&&MagApi.shouldUseBackend()&&(!bc||!bc.mag||!bc.mag.length)){
    return;
  }
  if(bc&&bc.mag&&bc.mag.length){
    const mag=[
      bc.mag.map(r=>Number(r.magX||r.mag_x||0)),
      bc.mag.map(r=>Number(r.magY||r.mag_y||0)),
      bc.mag.map(r=>Number(r.magZ||r.mag_z||0))
    ];
    const imu=bc.imu&&bc.imu.length?[bc.imu.map(r=>Number(r.accelX||r.accel_x||0))]:null;
    drawLineChart('magChart',mag,['#bc8cff','#58a6ff','#3fb950'],state.replayPos);
    if(imu) drawLineChart('imuChart',imu,['#f0883e'],state.replayPos);
    return;
  }
  const n=200;
  const mag=[Array.from({length:n},(_,i)=>0.5+Math.sin(i*.05)*.2+Math.random()*.04),Array.from({length:n},(_,i)=>0.4+Math.cos(i*.04)*.15),Array.from({length:n},(_,i)=>0.6+Math.sin(i*.06)*.1)];
  const imu=[Array.from({length:n},(_,i)=>0.5+Math.random()*.08)];
  drawLineChart('magChart',mag,['#bc8cff','#58a6ff','#3fb950'],state.replayPos);
  drawLineChart('imuChart',imu,['#f0883e'],state.replayPos);
}

// ========== 监控遥测 ==========
function startMonitor(){
  stopMonitor();
  const stream=$('telemStream');
  if(stream) stream.innerHTML='';
  if(typeof MagLive!=='undefined'&&MagLive.startMonitorLive&&MagLive.startMonitorLive()){
    return;
  }
  timers.telem=setInterval(()=>{
    if(state.view!=='monitor') return;
    const devTask=TASKS.find(x=>x.dev===state.selectedDev&&x.status==='执行中');
    const isNav=devTask?.type==='GNSS';
    const types=isNav?['nav','magnetic','imu','heartbeat']:['heartbeat','magnetic','gnss','imu'];
    const type=types[Math.floor(Math.random()*types.length)];
    if(state.telemFilter!=='all'&&state.telemFilter!==type) return;
    const t=new Date().toTimeString().slice(0,8);
    const d=DEVICES.find(x=>x.id===state.selectedDev);
    const nav=typeof simulateNavTelemetry==='function'?simulateNavTelemetry(state.selectedDev):null;
    const body={
      heartbeat:`online=true battery=${d?.battery||78}%`,
      magnetic:`Bx=${(23000+Math.random()*1000|0)} By=${(-1500+Math.random()*100|0)} Bz=${(45000+Math.random()*500|0)}`,
      gnss:`lat=${(31.23+Math.random()*.01).toFixed(4)} lon=${(121.45+Math.random()*.01).toFixed(4)} fix=4`,
      imu:`ax=${(Math.random()*.04).toFixed(3)} ay=${(Math.random()*.04-.02).toFixed(3)} az=9.81`,
      nav:nav?`PL=${nav.protectionLevel}m score=${nav.matchScore} state=${nav.navState} ψ=${nav.heading}°`:'—',
    };
    const colors={heartbeat:'var(--yellow)',magnetic:'var(--mag)',gnss:'var(--green)',imu:'var(--orange)',nav:'var(--red)'};
    const el=document.createElement('div');
    el.style.cssText=`padding:3px 0;border-bottom:1px dashed #21262d;color:${colors[type]};animation:fadeIn .2s`;
    el.innerHTML=`<span style="color:var(--muted)">${t}</span> [${type}] ${body[type]}${type==='nav'?` <span style="color:var(--muted)">telemetry/nav</span>`:''}`;
    stream.prepend(el);
    if(stream.children.length>60) stream.lastChild.remove();
    // 模拟进度
    TASKS.filter(t=>t.status==='执行中'&&t.dev.replace('UAV-','UAV-')===state.selectedDev).forEach(t=>{ if(t.progress<100) t.progress=Math.min(100,t.progress+0.1); });
  },700);
  timers.monitor=setInterval(()=>{
    if(state.view!=='monitor') return;
    Object.keys(state.devPositions).forEach(id=>{
      const p=state.devPositions[id];
      if(isDevConnected(DEVICES.find(d=>d.id===id)?.smState)){
        p.lon+= (Math.random()-.5)*.0003;
        p.lat+= (Math.random()-.5)*.0003;
      }
    });
    drawMap('monitorMap',{trajectory:true,devices:true,animate:true});
  },2000);
}
function stopMonitor(){
  if(typeof MagLive!=='undefined'&&MagLive.stopMonitorLive) MagLive.stopMonitorLive();
  clearInterval(timers.telem); clearInterval(timers.monitor);
  timers.telem=timers.monitor=null;
}

// ========== 回放 ==========
function updateReplayUI(){
  const pos=state.replayPos;
  $('tlThumb').style.left=(pos*100)+'%';
  $('tlFill').style.width=(pos*100)+'%';
  $('magPlayhead').style.left=(pos*100)+'%';
  $('imuPlayhead').style.left=(pos*100)+'%';
  $('gnssPlayhead') && ($('gnssPlayhead').style.left=(pos*100)+'%');
  const s=Math.floor(pos*4*3600);
  $('replayTime').textContent=`${String(8+Math.floor(s/3600)).padStart(2,'0')}:${String(Math.floor(s%3600/60)).padStart(2,'0')}:${String(s%60).padStart(2,'0')} / 12:00:00`;
}
function updateReplayMissionTag(){
  const el=$('replayMissionTag'); if(!el) return;
  el.textContent=state.replayMissionId?('#/data/replay/'+state.replayMissionId):'';
}
function openReplayForMission(missionId, prefer3d){
  state.replayMissionId=missionId||null;
  const sel=$('replayTaskSel');
  if(sel&&missionId){
    [...sel.options].forEach((o,i)=>{ if(o.textContent.startsWith(missionId)) sel.selectedIndex=i; });
  }
  if(prefer3d&&typeof checkWebGL==='function'&&checkWebGL()) state.replayViewMode='3d';
  if(typeof setHashRoute==='function'&&missionId) setHashRoute('/data/replay/'+missionId);
  switchView('replay');
  toast('加载回放 · '+missionId+(state.replayViewMode==='3d'?' · 3D 工作台':''));
}
function setReplayPos(pos){
  state.replayPos=Math.max(0,Math.min(1,pos));
  updateReplayUI();
  if(state.replayViewMode==='3d'&&typeof refreshReplayCesium==='function') refreshReplayCesium(state.replayPos);
  else drawMap('replayMap',{trajectory:true,replayPos:state.replayPos});
  drawReplayCharts();
  drawGnssReplayChart();
  const et=$('eventThumb'); if(et) et.style.left=(state.replayPos*100)+'%';
  if(typeof EventBus!=='undefined') EventBus.emit('replay:jump-to',{pos:state.replayPos,missionId:state.replayMissionId});
  if(typeof syncVisionFrames==='function') syncVisionFrames(state.replayPos);
}
function toggleReplay(){
  state.replayPlaying=!state.replayPlaying;
  $('playBtn').innerHTML=state.replayPlaying?'&#9646;&#9646;':'&#9654;';
  if(state.replayPlaying){
    const speed=parseFloat($('speedSel').value);
    timers.replay=setInterval(()=>{
      setReplayPos(state.replayPos+.002*speed);
      if(state.replayPos>=1){ state.replayPlaying=false; clearInterval(timers.replay); $('playBtn').innerHTML='&#9654;'; }
    },50);
  } else clearInterval(timers.replay);
}
function initTimelineDrag(){
  const tl=$('timeline'), thumb=$('tlThumb');
  let dragging=false;
  const setFromEvent=e=>{
    const rect=tl.getBoundingClientRect();
    setReplayPos((e.clientX-rect.left)/rect.width);
  };
  tl.addEventListener('click',e=>{ if(e.target!==thumb) setFromEvent(e); });
  thumb.addEventListener('mousedown',e=>{ dragging=true; e.preventDefault(); });
  document.addEventListener('mousemove',e=>{ if(dragging) setFromEvent(e); });
  document.addEventListener('mouseup',()=>dragging=false);
}

// ========== Drawer ==========
function openDrawer(mode){
  state.drawerMode=mode;
  state.drawerStep=0;
  $('drawerOverlay').classList.add('open');
  $('drawer').classList.add('open');
  if(mode==='create') renderCreateDrawer();
}
function closeDrawer(){
  $('drawerOverlay').classList.remove('open');
  $('drawer').classList.remove('open');
  state.drawerMode=null;
  $('drawerFooter').style.display='';
}
function renderCreateDrawer(){
  $('drawerTitle').textContent='新建任务 · 步骤 '+(state.drawerStep+1)+'/4';
  $('drawerBody').innerHTML=`
    <div class="steps">${['基本信息','航线规划','采集参数','终端绑定'].map((s,i)=>`<div class="step${i===state.drawerStep?' active':i<state.drawerStep?' done':''}" data-i="${i}">${i+1}. ${s}</div>`).join('')}</div>
    <div id="drawerStepContent"></div>`;
  $('drawerBody').querySelectorAll('.step').forEach(s=>s.addEventListener('click',()=>{ state.drawerStep=+s.dataset.i; renderCreateDrawer(); }));
  const c=$('drawerStepContent');
  if(state.drawerStep===0){
    c.innerHTML=`<div class="form-group"><label>任务类型</label><select id="newTaskType"><option>建图任务</option><option>复测任务</option><option>GNSS 拒止导航任务</option></select></div>
    <div class="form-group"><label>任务名称</label><input id="newTaskName" value="华东试验场-A区建图"></div>
    <div class="form-group"><label>项目区域</label><select id="newTaskRegion">${PROJECTS.map(p=>`<option value="${p.id}"${p.id===state.projectId?' selected':''}>${p.name}</option>`).join('')}</select></div>
    <div class="form-group" id="gnssMagField" style="display:none"><label>绑定磁图版本（GNSS 必填 · SM-3 生效态）</label><select id="newMagMap"><option value="">— 选择 —</option>${usableMagProducts(filterByProject(MAG_PRODUCTS)).map(m=>`<option value="${m.ver}">${m.ver} · ${m.alt} · ${sm3Label(m.sm3State)} · 有效期 ${m.expire}</option>`).join('')}</select></div>
    <div class="form-group" id="retestMagField" style="display:none"><label>关联原磁图（复测必填）</label><select>${MAG_PRODUCTS.map(m=>`<option>${m.ver}</option>`).join('')}</select></div>
    <div class="form-group"><label>备注</label><textarea id="newTaskNote" rows="2">A 区磁图空白，需完整覆盖</textarea></div>`;
    $('newTaskType')?.addEventListener('change',e=>{
      $('gnssMagField').style.display=e.target.value.includes('GNSS')?'block':'none';
      $('retestMagField').style.display=e.target.value.includes('复测')?'block':'none';
    });
    if(typeof appendCreateDrawerAlgFields==='function') appendCreateDrawerAlgFields();
  }
  else if(state.drawerStep===1){ c.innerHTML=`<div class="map-box" style="height:260px;margin-bottom:12px" id="drawerMap"></div>
    <div class="form-row"><div class="form-group"><label>航线生成</label><select id="routeGen"><option>网格自动生成</option><option>手动选点</option></select></div>
    <div class="form-group"><label>航点数量</label><input id="waypointCnt" value="24" readonly></div></div>
    <button class="btn btn-sm" id="genRouteBtn">重新生成航线</button>
    <button class="btn btn-sm btn-danger" id="conflictCheckBtn">禁飞冲突检测</button>`;
    setTimeout(()=>drawMap('drawerMap',{editable:true,showConflict:true}),250);
    $('genRouteBtn')?.addEventListener('click',()=>{ $('waypointCnt').value=16+Math.floor(Math.random()*16); toast('航线已生成 '+$('waypointCnt').value+' 个航点'); drawMap('drawerMap',{editable:true}); });
    $('conflictCheckBtn')?.addEventListener('click',checkGisConflict);
  }
  else if(state.drawerStep===2) c.innerHTML=`<div class="form-row"><div class="form-group"><label>高度层</label><select><option>100m</option><option>50m</option></select></div>
    <div class="form-group"><label>采样率 Hz</label><input type="range" min="50" max="200" value="100" id="sampleRate" oninput="this.nextElementSibling.textContent=this.value+' Hz'"><span>100 Hz</span></div></div>
    <div class="form-row"><div class="form-group"><label>分辨率 m</label><input value="5"></div><div class="form-group"><label>速度 m/s</label><input value="8"></div></div>
    <div class="form-group"><label>传感器</label><div style="display:flex;gap:14px;font-size:12px;margin-top:4px"><label><input type="checkbox" checked> 磁力计</label><label><input type="checkbox" checked> IMU</label><label><input type="checkbox" checked> GNSS</label><label><input type="checkbox"> 相机</label></div></div>`;
  else c.innerHTML=`<p style="font-size:12px;color:var(--muted);margin-bottom:8px">选择绑定终端（冲突自动检测）</p>
    ${filterByProject(DEVICES).filter(d=>isDevConnected(d.smState)).map(d=>{
      const calibOk=typeof isCalibValid==='function'?isCalibValid(d.id):true;
      return `<label style="display:flex;align-items:center;gap:8px;padding:8px;margin-bottom:4px;background:var(--bg);border-radius:6px;cursor:pointer;font-size:12px;border:1px solid var(--border)">
      <input type="checkbox" name="bindDev" value="${d.id}" ${d.smState==='ONLINE'?'checked':''}> <b>${d.id}</b> · ${d.model} · ${sm2Label(d.smState)} · 标定:${calibOk?'<span style="color:var(--green)">有效</span>':'<span style="color:var(--red)">缺失</span>'} · ${d.task==='—'?'<span style="color:var(--green)">空闲</span>':'<span style="color:var(--yellow)">占用:'+d.task+'</span>'}
    </label>`;}).join('')}
    <div style="margin-top:10px;padding:10px;background:rgba(210,153,34,.1);border:1px solid var(--yellow);border-radius:6px;font-size:11px;color:var(--yellow)">⚠ UAV-003 时间冲突 2h，建议选择 UAV-005</div>`;
  $('prevStep').style.display=state.drawerStep>0?'':'none';
  $('nextStep').textContent=state.drawerStep===3?'提交审核':'下一步';
}
function openTaskDetail(id){
  const t=(typeof MagApi!=='undefined'&&MagApi.findTaskByIdOrCode)?MagApi.findTaskByIdOrCode(id):TASKS.find(x=>x.id===id);
  if(!t) return;
  state.selectedTask=t.id;
  state._detailPaintSeq=(state._detailPaintSeq||0)+1;
  const paintSeq=state._detailPaintSeq;
  if(typeof setHashRoute==='function') setHashRoute('/mission/'+t.id);

  function paintTaskDetail(task){
    if(paintSeq!==state._detailPaintSeq) return;
    const detailId=task.id;
    $('drawerOverlay').classList.add('open');
    $('drawer').classList.add('open');
    $('drawerTitle').textContent='任务详情 · '+detailId;
    $('drawerFooter').style.display='none';
    const idx=smIdx(task.smState);
    const wpCount=task.waypoints||(task._routeCoords?task._routeCoords.length:0);
    const detailHtml=typeof renderConfigurableDetail==='function'?renderConfigurableDetail(task):`
    <div class="stat-row"><span class="k">类型</span><span>${task.type}任务</span></div>
    <div class="stat-row"><span class="k">区域</span><span>${task.region}</span></div>
    <div class="stat-row"><span class="k">航点/采样</span><span>${wpCount} 点 · ${task.sampleRate} Hz</span></div>`;
    $('drawerBody').innerHTML=`
    <div class="stat-row"><span class="k">状态 (SM-1)</span><span class="tag ${STATUS_TAG[task.status]||'tag-draft'}">${smLabel(task.smState)}</span></div>
    ${detailHtml}
    ${task.magMap?`<div class="stat-row"><span class="k">绑定磁图</span><span>${task.magMap}</span></div>`:''}
    ${typeof renderTaskDetailAlgExtras==='function'?renderTaskDetailAlgExtras(task):''}
    ${task.protectionLevel?`<div class="stat-row"><span class="k">保护等级 PL</span><span style="color:${task.protectionLevel>3?'var(--red)':'var(--green)'}">${task.protectionLevel}m</span></div>`:''}
    <div style="margin:16px 0"><div style="font-size:11px;color:var(--muted);margin-bottom:6px">14 态状态机 SM-1</div>
      <div class="state-flow" style="flex-wrap:wrap">${SM1_STATES.filter(s=>!['CANCELLED'].includes(s.key)).map((s,i)=>`<span class="state-node${s.key===task.smState?' current':i<idx?' passed':''}" title="${s.key}">${s.label}</span>`).join('')}</div></div>
    <div class="map-box" style="height:320px;margin:12px 0" id="detailMap" data-mission-id="${task.id}"></div>
    <div style="display:flex;gap:8px;flex-wrap:wrap;margin-bottom:8px">
      ${['EXECUTING','COMPLETED','COLLECTING','ARCHIVED','FAILED'].includes(task.smState)?`<button class="btn btn-sm btn-primary" id="openReplay3dBtn">3D 回放</button>`:''}
      <button class="btn btn-sm" id="openReplay2dBtn">2D 回放</button>
      <button class="btn btn-sm" id="openGisRouteBtn">GIS 航线</button>
      <button class="btn btn-sm" id="openParamBtn">修改参数</button>
    </div>
    <div style="display:flex;gap:8px;flex-wrap:wrap">${getTaskActions(task).replace(/data-act/g,'data-act2')}</div>`;
    const mapOpts=(typeof MagApi!=='undefined'&&MagApi.buildTaskDetailMapOpts)
      ?MagApi.buildTaskDetailMapOpts(task)
      :{trajectory:true,devices:true};
    if(typeof cleanupMapDualView==='function') cleanupMapDualView('detailMap');
    if(typeof destroyMap==='function') destroyMap('detailMap');
    if(typeof setMapViewMode==='function') setMapViewMode('detailMap','2d');
    setTimeout(()=>{
      if(paintSeq!==state._detailPaintSeq) return;
      drawMap('detailMap',mapOpts);
      if(typeof refreshCesiumScene==='function'&&typeof getMapViewMode==='function'&&getMapViewMode('detailMap')==='3d'){
        refreshCesiumScene('detailMap');
      }
    },280);
    $('openReplay3dBtn')?.addEventListener('click',()=>{ closeDrawer(); openReplayForMission(detailId,true); });
    $('openReplay2dBtn')?.addEventListener('click',()=>{ closeDrawer(); state.replayViewMode='2d'; openReplayForMission(detailId,false); });
    $('openGisRouteBtn')?.addEventListener('click',()=>{
      closeDrawer(); switchView('gis');
      const route=(typeof MagApi!=='undefined'&&MagApi.resolveTaskRouteCoords)?MagApi.resolveTaskRouteCoords(task):null;
      if(route&&typeof validateRouteCoords==='function'){
        const v=validateRouteCoords(route);
        toast(v.valid?'航线校验通过':'航线校验 '+v.issues.length+' 处问题',v.valid?'ok':'warn');
      } else toast('已定位作业航线');
    });
    $('openParamBtn')?.addEventListener('click',()=>{ if(typeof openParamModal==='function') openParamModal(detailId); });
    $('drawerBody').querySelectorAll('[data-act2]').forEach(btn=>btn.addEventListener('click',e=>{ e.stopPropagation(); handleTaskAction(btn.dataset.act2,detailId); }));
  }

  if(task._backendId&&typeof MagApi!=='undefined'&&MagApi.shouldUseBackend&&MagApi.shouldUseBackend()&&MagApi.fetchMissionById){
    MagApi.fetchMissionById(task._backendId).then(function(row){
      if(paintSeq!==state._detailPaintSeq) return;
      if(typeof MagApi.mergeMissionTask==='function') MagApi.mergeMissionTask(task,row);
      paintTaskDetail(task);
    }).catch(function(){
      if(paintSeq!==state._detailPaintSeq) return;
      paintTaskDetail(task);
    });
    return;
  }
  paintTaskDetail(t);
}

// ========== Modal ==========
function openModal(type, id){
  const t=TASKS.find(x=>x.id===id);
  const conflictInfo=typeof checkRouteNfzConflict==='function'?checkRouteNfzConflict():{hasConflict:false,waypointIds:[],message:'未发现禁飞冲突'};
  const conflictList=typeof buildConflictListHtml==='function'?buildConflictListHtml(conflictInfo):'';
  const conflictBody=`<div style="padding:12px;background:rgba(248,81,73,.1);border:1px solid var(--red);border-radius:6px;font-size:12px;color:var(--red)">${conflictInfo.message}${conflictInfo.hasConflict?'<br><br>冲突航点：#'+conflictInfo.waypointIds.join(', #')+'<br>建议调整航线或申请禁飞豁免':'<br><br>当前航线可安全发布'}</div>${conflictList}<div class="map-box" style="height:160px;margin-top:10px" id="conflictMap"></div>`;
  const previewVer=state._previewGisVer;
  const previewBody=previewVer?`<div class="stat-row"><span class="k">版本</span><span>v${previewVer.version}</span></div>
    <div class="stat-row"><span class="k">日期</span><span>${previewVer.date}</span></div>
    <div class="stat-row"><span class="k">操作人</span><span>${previewVer.user}</span></div>
    <div class="stat-row"><span class="k">说明</span><span>${previewVer.note}</span></div>
    <div class="stat-row"><span class="k">名称</span><span>${previewVer.snapshot?.name||'—'}</span></div>
    <div class="stat-row"><span class="k">坐标</span><span>${previewVer.snapshot?.coords||'—'}</span></div>
    <pre style="font-size:10px;background:var(--bg);padding:8px;border-radius:6px;overflow:auto;max-height:120px;margin-top:8px">${JSON.stringify(previewVer.snapshot?.geometry,null,2)}</pre>`:'';
  const configs={
    approve:{title:'审核通过',body:`确认通过 <b>${id}</b>？通过后需发布并分发终端。`,action:'通过',cls:'btn-primary',onOk:()=>{
      if(!t) return;
      if(canUseMissionBackend(t)){
        MagApi.approveMission(t).then(function(){ toast('审核通过'); addAudit('审核通过',ROLES[state.roleIdx].name,id); closeDrawer(); })
          .catch(function(e){ toast('审核失败：'+e.message,'err'); });
        return;
      }
      t.smState='APPROVED'; t.status='已通过'; toast('审核通过'); addAudit('审核通过',ROLES[state.roleIdx].name,id); renderTasks(); renderDashboard(); closeDrawer(); }},
    reject:{title:'驳回任务',body:'<textarea id="rejectReason" rows="3" style="width:100%;background:var(--bg);border:1px solid var(--border);color:var(--text);padding:8px;border-radius:6px;font-size:12px" placeholder="请输入驳回原因（必填）..."></textarea>',action:'驳回',cls:'btn-danger',onOk:()=>{
      if(!t) return;
      const reason=$('rejectReason')?.value?.trim()||'';
      if(!reason){ toast('请填写驳回原因','warn'); return false; }
      if(canUseMissionBackend(t)){
        MagApi.rejectMission(t, reason).then(function(){ toast('任务已驳回','warn'); addAudit('审核驳回',ROLES[state.roleIdx].name,id); closeDrawer(); })
          .catch(function(e){ toast('驳回失败：'+e.message,'err'); });
        return;
      }
      t.smState='REJECTED'; t.status='已驳回'; toast('任务已驳回','warn'); addAudit('审核驳回',ROLES[state.roleIdx].name,id); renderTasks(); closeDrawer(); }},
    dispatch:{title:'终端分发',body:`<p style="font-size:12px;margin-bottom:8px">选择终端下发任务 <b>${id}</b>：</p>
      ${filterByProject(DEVICES).filter(d=>isDevConnected(d.smState)).map(d=>`<label style="display:block;padding:6px;font-size:12px"><input type="checkbox" name="dispDev" value="${d.id}" ${d.smState==='ONLINE'?'checked':''}> ${d.id} · ${d.model} · ${sm2Label(d.smState)} · ${d.task==='—'?'空闲':'占用:'+d.task}</label>`).join('')}
      <p style="font-size:11px;color:var(--muted);margin-top:8px">将通过 MQTT v1/{sn}/cmd/task 下发，等待 ACK</p>`,action:'开始分发',cls:'btn-primary',onOk:()=>{
      if(!t) return;
      const finishDispatch=function(){
        t.dev='UAV-001'; t.progress=5;
        const dev=DEVICES.find(d=>d.id==='UAV-001'); if(dev){ dev.smState='BUSY'; dev.task=id.replace('MAP-2026-','MAP-'); }
        addAudit('终端分发','system',id); renderDevices(); toast('UAV-001 ACK 确认，任务执行中 (SM-2 → BUSY)'); closeDrawer();
      };
      if(canUseMissionBackend(t)){
        MagApi.dispatchMission(t).then(function(){
          toast('指令已经网关 MQTT 下发，等待终端 mission/up 回执自动 ACK');
          t.smState='DISPATCHING'; t.status='分发中'; renderTasks();
        }).catch(function(e){ toast('分发失败：'+e.message,'err'); });
        return;
      }
      t.smState='DISPATCHING'; t.status='分发中'; toast('指令已下发，等待 ACK…');
      setTimeout(()=>{ t.smState='EXECUTING'; t.status='执行中'; finishDispatch(); renderTasks(); },1500);
      }},
    cancel:{title:'取消任务',body:`确认取消 <b>${id}</b>？未回收数据将保留，需填写原因。`,action:'确认取消',cls:'btn-danger',onOk:()=>{
      if(!t) return;
      if(canUseMissionBackend(t)){
        MagApi.cancelMission(t).then(function(){ toast('任务已取消','warn'); addAudit('任务取消',ROLES[state.roleIdx].name,id); closeDrawer(); })
          .catch(function(e){ toast('取消失败：'+e.message,'err'); });
        return;
      }
      t.smState='CANCELLED'; t.status='已取消'; toast('任务已取消','warn'); addAudit('任务取消',ROLES[state.roleIdx].name,id); renderTasks(); closeDrawer(); }},
    conflict:{title:'禁飞冲突检测 (ST_Intersects)',body:conflictBody,action:conflictInfo.hasConflict?'调整航线':'关闭',cls:conflictInfo.hasConflict?'btn-primary':'btn',onOk:()=>{ if(conflictInfo.hasConflict){ switchView('gis'); toast('请手动调整冲突航点','warn'); } }},
    conflictBlock:{title:'发布被阻断 — 禁飞冲突',body:conflictBody+'<p style="font-size:11px;color:var(--muted);margin-top:8px">任务 <b>'+(id||'')+'</b> 须先消除空间冲突后方可发布 (FR-4.3)</p>',action:'调整航线',cls:'btn-primary',onOk:()=>{ switchView('gis'); toast('发布已阻断，请调整航线后重试','warn'); }},
    magRollback:{title:'磁图版本回滚',body:`确认回滚至 <b>${id||'v2.1'}</b>？当前 v2.3 将被替换，已分发终端将收到 OTA 通知。`,action:'确认回滚',cls:'btn-danger',onOk:()=>{ toast('磁图已回滚至 '+id,'warn'); addAudit('磁图回滚','admin',id); }},
    ota:{title:'OTA 升级',body:`确认对 <b>${id||state.selectedDev}</b> 推送 FW-1.9.0？<br><span style="font-size:11px;color:var(--green)">✓ 签名校验通过</span>`,action:'开始升级',cls:'btn-primary',onOk:()=>startOta()},
    config:{title:'参数配置',body:`<div class="form-group"><label>采样率 Hz</label><input id="cfgSampleRate" value="100"></div><div class="form-group"><label>回传间隔 s</label><input id="cfgUploadInterval" value="5"></div><div class="form-group"><label>缓存上限 MB</label><input id="cfgCacheMb" value="512"></div>
      <div class="form-group" style="margin-top:10px;padding-top:10px;border-top:1px solid var(--border)"><label>magCalib 系数 (ALG-V1)</label>
      <textarea id="cfgMagCalib" rows="3" style="width:100%;font-family:Consolas;font-size:10px;background:var(--bg);border:1px solid var(--border);color:var(--text);padding:6px;border-radius:6px">{"version":"CAL-v1.0","bHard":[12.3,-5.1,8.7],"validTo":"2026-12-01"}</textarea></div>`,action:'下发配置',cls:'btn-primary',onOk:()=>{
      const dev=DEVICES.find(x=>x.id===(id||state.selectedDev));
      let magCalib={}; try{ magCalib=JSON.parse($('cfgMagCalib')?.value||'{}'); }catch(e){}
      const params={sampleRateHz:+$('cfgSampleRate')?.value||100,uploadIntervalSec:+$('cfgUploadInterval')?.value||5,cacheLimitMb:+$('cfgCacheMb')?.value||512,magCalib:magCalib};
      const useBack=typeof MagApi!=='undefined'&&MagApi.shouldUseBackend&&MagApi.shouldUseBackend();
      if(useBack&&dev&&dev._backendId!=null){
        MagApi.updateDevice({id:dev._backendId,params:JSON.stringify(params)})
          .then(()=>MagApi.loadBackendDevices())
          .then(()=>toast('参数已入库并下发 cmd/config，等待 ACK'))
          .catch(e=>toast('参数下发失败：'+e.message,'warn'));
        return;
      }
      toast('cmd/config 已下发（含 magCalib），等待 ACK');
    }},
    upgrade:{title:'版本升级',body:'确认升级至 v1.3.0？灰度发布 20% 实例。',action:'确认升级',cls:'btn-primary',onOk:()=>toast('升级任务已启动')},
    rollback:{title:'一键回滚',body:'确认回滚至 v1.1.0？',action:'确认回滚',cls:'btn-danger',onOk:()=>toast('回滚完成','warn')},
    register:{title:'注册设备',body:'<div class="form-group"><label>序列号</label><input id="newDevId" value="UAV-014"></div><div class="form-group"><label>型号</label><select id="newDevModel"><option>DJI-M300</option><option>自研-T1</option></select></div>',action:'注册',cls:'btn-primary',onOk:()=>{
      const sn=$('newDevId').value.trim();
      const model=$('newDevModel')?.value||'DJI-M300';
      const useBack=typeof MagApi!=='undefined'&&MagApi.shouldUseBackend&&MagApi.shouldUseBackend();
      if(!sn){ toast('请输入序列号','warn'); return; }
      if(useBack){
        MagApi.registerDevice({sn,model,onlineStatus:'REGISTERED'})
          .then(()=>MagApi.loadBackendDevices())
          .then(()=>{ toast('设备注册成功 (SM-2 REGISTERED) · 已入库'); renderDashboard(); })
          .catch(e=>toast('注册失败：'+e.message,'warn'));
        return;
      }
      DEVICES.push({id:sn,model,smState:'REGISTERED',battery:null,task:'—',map:'—',fw:'—',signal:null,cert:'待签发',projectId:state.projectId});
      toast('设备注册成功 (SM-2 REGISTERED)'); renderDevices(); renderDashboard(); }},
    gisVersionPreview:{title:'空间对象版本预览 · v'+(previewVer?.version||''),body:previewBody,action:'关闭',cls:'btn',onOk:()=>{ state._previewGisVer=null; }},
  };
  const cfg=configs[type];
  $('modalContent').innerHTML=`<h3>${cfg.title}</h3><p style="font-size:12px;color:var(--muted);margin-bottom:12px">${cfg.body}</p>
    <div class="modal-actions"><button class="btn" id="modalCancel">取消</button><button class="btn ${cfg.cls}" id="modalOk">${cfg.action}</button></div>`;
  $('modalOverlay').classList.add('open');
  if(type==='conflict'||type==='conflictBlock') setTimeout(()=>drawMap('conflictMap',{showConflict:true,editable:true}),250);
  $('modalCancel').addEventListener('click',closeModal);
  $('modalOk').addEventListener('click',()=>{ if(cfg.onOk()!==false) closeModal(); });
}
function closeModal(){
  $('modalOverlay').classList.remove('open');
  if(typeof destroyMap==='function') destroyMap('conflictMap');
}
function startOta(){
  const d=DEVICES.find(x=>x.id===state.selectedDev);
  if(d) d.smState='UPDATING';
  if(d&&typeof MagApi!=='undefined'&&MagApi.shouldUseBackend&&MagApi.shouldUseBackend()&&d._backendId!=null){
    MagApi.updateDevice({id:d._backendId,onlineStatus:'UPDATING'}).catch(()=>{});
  }
  renderDevices(); renderDevDetail();
  const bar=$('otaBar'), pct=$('otaPct'), wrap=$('otaProgress');
  if(!wrap) return;
  wrap.classList.add('show');
  let p=0;
  const tm=setInterval(()=>{
    p+=Math.random()*8;
    if(p>=100){
      p=100; clearInterval(tm);
      toast('OTA 升级完成 (SM-2 → ONLINE)');
      if(d){ d.smState='ONLINE'; d.fw='1.9.0'; }
      renderDevDetail(); renderDevices();
      if(d&&typeof MagApi!=='undefined'&&MagApi.shouldUseBackend&&MagApi.shouldUseBackend()&&d._backendId!=null){
        MagApi.updateDevice({id:d._backendId,onlineStatus:'ONLINE',fwVersion:'1.9.0'})
          .then(()=>MagApi.loadBackendDevices())
          .catch(e=>toast('固件状态同步失败：'+e.message,'warn'));
      }
      return;
    }
    bar.style.width=p+'%'; pct.textContent=Math.floor(p)+'%';
  },400);
}

function setRoleByIndex(idx){
  if(idx<0||idx>=ROLES.length) return;
  state.roleIdx=idx;
  const r=ROLES[idx];
  $('userName').textContent=r.name;
  $('userRole').textContent=r.role+' · 点击切换';
  $('userAvatar').textContent=r.avatar;
  if(!hasPerm(state.view)) switchView(r.perms[0]);
  else buildNav();
  updateHeaderBtn();
  renderTasks();
  if(state.view==='gis'){ renderGisTree(); if(typeof syncGisViewMode==='function') syncGisViewMode(); }
}

// ========== 角色切换 ==========
function switchRole(){
  state.roleIdx=(state.roleIdx+1)%ROLES.length;
  const r=ROLES[state.roleIdx];
  $('userName').textContent=r.name;
  $('userRole').textContent=r.role+' · 点击切换';
  $('userAvatar').textContent=r.avatar;
  if(!hasPerm(state.view)) switchView(r.perms[0]);
  else buildNav();
  updateHeaderBtn();
  renderTasks();
  if(state.view==='dashboard') renderDashboard();
  if(state.view==='gis'){ renderGisTree(); if(typeof syncGisViewMode==='function') syncGisViewMode(); }
  const acl=typeof getSpatialAccess==='function'?getSpatialAccess():'write';
  toast('已切换角色：'+r.role+(state.view==='gis'?' · 空间权限:'+acl:''));
}

// ========== 生产模拟 ==========
function simProduction(){
  if(state.prodStep<4){
    state.prodStep++;
    state.prodProgress=Math.min(100,state.prodProgress+8+Math.random()*10);
    const pq=PROD_QUEUE.find(p=>p.id==='PROD-0045');
    if(pq&&pq.smState==='RUNNING') toast('流水线推进 → '+['原始数据','预处理','磁图解算','质量校验','成品入库'][state.prodStep]);
  } else {
    state.prodProgress=100;
    const pq=PROD_QUEUE.find(p=>p.id==='PROD-0045');
    if(pq){ pq.smState='SUCCEEDED'; pq.progress=100; }
    toast('磁图成品已入库！(SM-4 SUCCEEDED)');
  }
  renderProduction();
}

// ========== 初始化 ==========
function init(){
  if(typeof initGisTypeCatalog==='function') initGisTypeCatalog();
  buildNav();
  renderDashboard();
  renderTasks();
  renderDevices();
  renderDevDetail();
  drawDashboardMap();
  renderMagTable();
  renderAlerts();
  renderDataResults();
  renderSystem();
  renderOpsAlt('svc');
  initV2();
  if(typeof initFeRuntime==='function') initFeRuntime();
  if(typeof initAllGaps==='function') initAllGaps();
  if(typeof initAlgV1==='function') initAlgV1();
  if(typeof renderGlobalPlaylist==='function') renderGlobalPlaylist();
  if(typeof initGisVersions==='function') initGisVersions();
  renderGisTree();
  renderProduction();
  drawMap('coverageMap',{coverage:true});

  // 回放任务选择
  $('replayTaskSel').innerHTML=TASKS.filter(t=>t.progress>0).map(t=>`<option>${t.id} · ${t.name}</option>`).join('');

  // 事件绑定
  $('roleSwitcher').addEventListener('click',switchRole);
  $('headerAction').addEventListener('click',()=>{
    if(state.view==='mission-plan'){ if(typeof submitMissionPlan==='function') submitMissionPlan(); return; }
    if(state.view==='tasks') openDrawer('create');
    else if(state.view==='devices') openModal('register');
    else if(state.view==='gis'){ state.gisTool='poly'; toast('进入绘制模式'); drawMap('gisMap',{editable:true,showConflict:true}); }
  });
  $('btnRefresh').addEventListener('click',async()=>{
    if(typeof MagApi!=='undefined'&&MagApi.shouldUseBackend()){
      try{ await MagApi.hydrateAppData(); toast('已从 Java 后端刷新业务数据'); }
      catch(e){ toast('后端刷新失败：'+(e.message||e),'err'); }
    }
    renderDashboard(); renderTasks(); renderDevices(); renderMagTable(); renderAlerts(); renderGisTree();
  });
  $('closeDrawer').addEventListener('click',closeDrawer);
  $('drawerOverlay').addEventListener('click',closeDrawer);
  $('drawer').addEventListener('click',e=>e.stopPropagation());
  $('prevStep').addEventListener('click',()=>{ if(state.drawerStep>0){ state.drawerStep--; renderCreateDrawer(); }});
  $('nextStep').addEventListener('click',()=>{
    if(state.drawerMode!=='create') return;
    if(state.drawerStep<3){ state.drawerStep++; renderCreateDrawer(); }
    else{
      const name=$('newTaskName')?.value||'新任务';
      const type=$('newTaskType')?.value||'建图任务';
      const tp=type.includes('GNSS')?'GNSS':type.includes('复测')?'复测':type.includes('标定')?'标定':'建图';
      if(tp==='GNSS'&&!$('newMagMap')?.value){ toast('GNSS 任务必须绑定有效磁图版本','err'); return; }
      const task=typeof buildCreateTaskFromDrawer==='function'?buildCreateTaskFromDrawer(name,type):{id:'MAP-2026-'+String(Math.floor(Math.random()*9000+1000)),type:tp,name,status:'待审核',smState:'PENDING_REVIEW',dev:'—',progress:0,time:new Date().toLocaleString('zh-CN'),region:PROJECTS.find(p=>p.id===state.projectId)?.name||'华东试验场',waypoints:24,sampleRate:100,magMap:$('newMagMap')?.value||null,projectId:state.projectId};
      TASKS.unshift(task);
      toast('任务「'+name+'」已提交审核'); addAudit('创建任务',ROLES[state.roleIdx].name,task.id); closeDrawer(); state.drawerStep=0; state._prefillTaskType=null; renderTasks(); renderDashboard();
    }
  });
  $('taskTabs').addEventListener('click',e=>{
    if(!e.target.classList.contains('tab')) return;
    if(e.target.dataset.type==='plan'){
      if(typeof setHashRoute==='function') setHashRoute('/mission/plan');
      switchView('mission-plan');
      return;
    }
    document.querySelectorAll('#taskTabs .tab').forEach(t=>t.classList.remove('active'));
    e.target.classList.add('active');
    state.taskTypeTab=e.target.dataset.type;
    renderTasks();
  });
  $('taskStatusFilter').addEventListener('change',e=>{ state.taskStatusFilter=e.target.value; renderTasks(); });
  $('alertTabs').addEventListener('click',e=>{
    if(!e.target.dataset.level) return;
    document.querySelectorAll('#alertTabs .tab').forEach(t=>t.classList.remove('active'));
    e.target.classList.add('active');
    state.alertTab=e.target.dataset.level;
    renderAlerts();
  });
  $('sysTabs').addEventListener('click',e=>{
    if(!e.target.dataset.st) return;
    document.querySelectorAll('#sysTabs .tab').forEach(t=>t.classList.remove('active'));
    e.target.classList.add('active');
    renderSystem(e.target.dataset.st);
  });
  $('telemFilters').addEventListener('click',e=>{
    if(!e.target.dataset.f) return;
    $('telemFilters').querySelectorAll('.btn').forEach(b=>b.classList.remove('active'));
    e.target.classList.add('active');
    state.telemFilter=e.target.dataset.f;
    toast('遥测过滤：'+e.target.dataset.f);
  });
  $('srchBtn').addEventListener('click',()=>renderDataResults({task:$('srchTask').value,dev:$('srchDev').value,type:$('srchType').value,kw:$('srchKw').value}));
  $('srchReset').addEventListener('click',()=>{ ['srchTask','srchDev','srchKw'].forEach(id=>$(id).value=''); $('srchType').value=''; renderDataResults(); });
  $('clearTodos').addEventListener('click',()=>{ state.todos.forEach(t=>t.done=true); renderDashboard(); toast('全部待办已完成'); });
  $('simProdBtn').addEventListener('click',simProduction);
  $('playBtn').addEventListener('click',toggleReplay);
  $('stepBack').addEventListener('click',()=>setReplayPos(state.replayPos-.05));
  $('stepFwd').addEventListener('click',()=>setReplayPos(state.replayPos+.05));
  $('speedSel').addEventListener('change',()=>{ if(state.replayPlaying){ toggleReplay(); toggleReplay(); }});
  $('backupBtn')?.addEventListener('click',()=>toast('备份任务已启动，预计 15 分钟'));
  $('upgradeBtn')?.addEventListener('click',()=>openModal('upgrade'));
  $('rollbackBtn')?.addEventListener('click',()=>openModal('rollback'));
  $('regDevBtn').addEventListener('click',()=>openModal('register'));
  $('gisNewBtn').addEventListener('click',()=>{ state.gisDrawTarget='new'; state.gisTool='poly'; toast('绘制新面，完成后写入数据库'); drawMap('gisMap',{editable:true,showConflict:true}); });
  $('pyGoAlgo')?.addEventListener('click',()=>switchView('algo'));
  $('modalOverlay').addEventListener('click',e=>{ if(e.target===$('modalOverlay')) closeModal(); });
  initTimelineDrag();

  timers.clock=setInterval(()=>{ const _c=$('clock'); if(_c) _c.textContent=new Date().toLocaleString('zh-CN'); },1000);

  // 引导（登录后显示）
  $('startGuide')?.addEventListener('click',()=>{ $('guideOverlay').style.display='none'; toast('V2 原型：SM-2/SM-4 八态、项目切换、业务报表导出'); });
}

window.setRoleByIndex = setRoleByIndex;

async function magBoot(){
  if(!window.drawMap){ requestAnimationFrame(magBoot); return; }
  if(typeof ensureCesiumReady==='function'){
    try{ await ensureCesiumReady(); }catch(e){ console.warn('[magBoot] Cesium ready probe failed', e); if(typeof configureCesium==='function') configureCesium(); }
  }else if(typeof configureCesium==='function'){
    configureCesium();
  }
  if(typeof MagApi!=='undefined'&&MagApi.shouldUseBackend()){
    try{
      await MagApi.hydrateAppData();
      state._magBackend=true;
    }catch(e){
      console.warn('[MagApi] bootstrap failed',e);
      if(_magApiMode()&&typeof toast==='function') toast('后端业务数据加载失败：'+(e.message||e),'err');
    }
  }
  if(!window.__MAG_APP_INIT__){
    window.__MAG_APP_INIT__=true;
    init();
  }
}
window.magBoot=magBoot;
if(!window.__MAG_VUE_HOST__) document.addEventListener('DOMContentLoaded',magBoot);
