# 广东海洋大学正方教务系统（WebVPN）接口地图

> **文档版本**：v1.0　**采集日期**：2026-12-30　**适用角色**：学生（`jsdm=xs`）　**学校代码**：`xxdm=10566`　**状态**：已脱敏，可公开使用
>
> **文档说明**：本文档基于已登录的浏览器会话，对广东海洋大学正方教务系统（校外经 WebVPN 微门户）学生端菜单页、页面脚本与真实 XHR 请求进行整理，覆盖 39 个学生菜单与 625 条接口，供学习、研究和开发广海教务相关工具（课表、考试、成绩、空教室、学业情况等）参考使用。
>
> **脱敏说明**：本文档不包含账号、密码、Cookie、CAS 票据、Session 值，也不包含姓名、学号、教师姓名、个人课表 / 成绩 / 考试明细等个人信息。示例只保留字段名、公开参数与占位符（如 `<学院代码>`、`<专业代号>`、`<func_widget_guid>`）；请求示例中的学期、日期等仅为格式示例。
>
> **使用须知**：所有接口均需使用本人教务账号正常登录后访问，本文档不提供绕过登录或批量抓取的方法。接口由学校教务系统提供并可能随版本更新变化，请遵守学校管理规定与相关法律法规，控制请求频率，仅用于个人学习与合法授权场景。
>
> **阅读导航**：要接新功能 → §4 核心接口详解；找某菜单背后的接口 → §2 菜单码总表；找系统里还有哪些接口 → §5 全量接口清单（625 条）；参考实现与实现建议 → §6；采集局限 → §7。
---

## 1. 接入、鉴权与通用约定

### 1.1 网络位置

| 访问方式 | 根地址 | 说明 |
|---|---|---|
| 校外（当前唯一可用） | `https://wfw.gdou.edu.cn/https://jw.gdou.edu.cn` | WebVPN 反代：把 `jw.gdou.edu.cn` 整站挂在 `/https://jw.gdou.edu.cn` 路径下；下文除特别注明外，所有 `/xxx/yyy.html` 都相对这个根。 |
| 校内 | `https://jw.gdou.edu.cn` | 校外实测超时；仅校园网内可访问。 |
| wfw 直连（不走 jw 前缀） | `https://wfw.gdou.edu.cn/<模块>/...` | 少数页面由前端直接请求（如 `xssygl/`、`jssygl/`、`kkqkcx/` 等），见 §4.13。 |

WebVPN 包裹规律：页面里的绝对地址被反代为 `https://wfw.gdou.edu.cn/https://jw.gdou.edu.cn/...`；页面 JS 的 `_path` 也是该前缀；`index_v5.js` 里的 `openWin` 会自动给菜单页追加 `layout=default`。

### 1.2 登录与会话

- **CAS 统一身份认证**：`GET https://wfw.gdou.edu.cn/authserver/login?service=https%3A%2F%2Fjw.gdou.edu.cn%2Fsso%2Fjziotlogin`；登录成功后由 `/sso/jziotlogin` 建立教务会话（服务端 `Set-Cookie`，前端拿不到也无需转发）。
- **会话探针**：`GET {apiBase}/xtgl/login_slogin.html`。已登录时返回教务框架/跳转；未登录时返回 CAS 登录页（客户端可据此判断登录态）。
- **鉴权**：纯 Cookie 会话（`JSESSIONID` 等，由 OkHttp 的 CookieJar / WebView 维护），没有额外 token 头；XHR 带 `X-Requested-With: XMLHttpRequest` 与 `Referer` 即可。
- **二次认证（敏感操作前置）**：`POST /reAuthCheck/changeReAuthType.do`、`GET /dynamicCode/getDynamicCodeByReauth.do`、`POST /reAuthCheck/reAuthSubmit.do`（登录流程中的敏感操作）。
- **会话失效表现**：返回 CAS 登录页 HTML，或 302 到 `authserver`；部分 XHR 返回非 JSON（登录页 HTML）。页面里前端有全局 `ajaxPrefilter` 做 URL 重写，原生请求不需要。

### 1.3 页面打开约定（重要）

- 所有菜单子页必须带 `&layout=default`（`openWin` 默认行为）。**直接 `goto` 不带 `layout=default` 会缺 jQuery/样式，页面报 `jQuery is not defined`（实测 32 个 page-error），点查询无任何请求。**
- 菜单页一般形如 `GET /{模块}/{页面}.html?gnmkdm=<菜单码>&layout=default`；部分页面自带查询串（如 `?echarts=1`、`?kklxdm=03`、`?doType=details`、`?flg=exw`、`?sqlx=xnkc`），此时 `gnmkdm` 与 `layout` 追加在后面。
- 静态资源路径为 `/zftal-ui-v5-1.0.2/...`、`/js/...`、`/css/...`，与接口无关。

### 1.4 请求与响应格式

- **XHR 方法**：绝大多数是 `POST`，`Content-Type: application/x-www-form-urlencoded; charset=UTF-8`（jQuery 默认序列化）。
- **jqGrid 查询接口**（`?doType=query`）通用 body 字段：

  ```
  _search=false
  nd=<毫秒时间戳>
  queryModel.showCount=15          # 每页条数；实测有 15 / 100 / 1500 / 10000 / 99999
  queryModel.currentPage=1
  queryModel.sortName=<字段名+>
  queryModel.sortOrder=asc|desc
  time=0
  ```
  再拼业务参数（`xnm`、`xqm`、`xxxx=` 等）。**把 `queryModel.showCount` 放大可以一页取全**（例如 N255076 传 10000、N151530 传 99999、N253513 传 1500 都能一次返回全量）。
- **jqGrid 响应结构**：

  ```json
  {"currentPage":1,"currentResult":0,"entityOrField":false,
   "items":[ ... ],
   "limit":15,"offset":0,"pageNo":0,"pageSize":15,"showCount":15,
   "sortName":" ","sortOrder":"asc","sorts":[],
   "totalCount":4,"totalPage":1,"totalResult":4}
  ```
  空结果：`items:[]`、`totalCount:0`、`totalResult:0`（仍为 200）。
- **下拉/通用列表响应**：JSON 数组，元素除业务字段外还夹带 `queryModel`、`userModel`、`pageable`、`rangeable`、`listnav`、`localeKey` 等模板字段，忽略即可。
- **列配置接口**：`POST /xtgl/zdpz_cxZdpzList.html?gnmkdm=<N>`，body `zd_fzdm=<N>-<key>`（如 `N305005-xs`、`N211205-kxcdlb`；有的页面传空串）。响应 `{"list":[{"align":"center","hidden":false,"index":"xnmmc","name":"xnmmc","number":2,"sfdjl":"0","width":"90px","yd_sfxs":"1","zd_align":"center","zd_hidden":"1 ","zd_index":"xnmmc","zd_name":"xnmmc","zd_number":"2"},...],"sfszdgr":"0"}`；无自定义列时 `{"list":[],"sfszdgr":"0"}`。
- **错误形态**：HTTP 200 + HTML 错误页（`<title>错误提示</title>`，正文“出错啦！”）；或纯字符串 `"没有访问权限!"`；或空响应。解析前先判断是不是 JSON。
- **字段风格**：多数列表返回“拼音首字母缩写”键（`kch`、`kcmc`、`xf`、`jd`、`xnm`、`xqm`），学业情况两接口返回全大写键（`KCH_ID`、`KCMC`、`JD`…），课表返回混合键（`kbList` 小写、`xsxx` 大写）。**同一业务含义在不同接口键名可能不同**，以 §4 各表为准。
- **学期参数口径**（实测）：`xnm` 为学年起始年（2026 表示 2026-2027 学年）；`xqm`：`3` → 第 1 学期（响应 `XQMMC="1"`、`XNMC="2026-2027"`），`12` → 第 2 学期（`XQMMC="2"`）。成绩/考试/课表/教室等所有带学期的接口都是这个口径。

---

## 2. 学生菜单（`gnmkdm`）总表

首页 `GET /xtgl/index_initMenu.html?jsdm=xs&_t=<ms>&echarts=1` 内嵌 39 个 `clickMenu('Nxxx','/path','中文名','null')`。页面文档已全部采集（✅），「实测」列表示是否抓到该页真实 XHR。

| 菜单码 | 菜单名 | 页面路径 | 页面已采集 | 实测查询 XHR |
|---|---|---|---|---|
| N12345 | 在线问答 | `/xtgl/zxwd_cxJwglxtZxwdIndex.html` | ✅ | ✅ 1 条 XHR |
| N1053 | 辅修报名 | `/fxgl/fxbm_cxXsfxbmIndex.html` | ✅ | — |
| N1056 | 重修报名 | `/cxbm/cxbm_cxXscxbmIndex.html` | ✅ | ✅ 1 条 XHR |
| N106204 | 学生转专业申请 | `/xszzy/xszzysqgl_cxXszzysqIndex.html?doType=details` | ✅ | ✅ 1 条 XHR |
| N2511 | 缓考、补修、退选报名 | `/jxrwbmgl/jxrwxmbm_cxJxrwxmbmIndex.html` | ✅ | ✅ 1 条 XHR |
| N4755 | 创新分申请 | `/xmfzgl/xmfzbm_cxXmfzbmIndex.html` | ✅ | ✅ 3 条 XHR |
| N151530 | 校内课程替代校内课程申请 | `/kcthgl/xskcthsq_cxXskcthIndex.html?sqlx=xnkc` | ✅ | ✅ 1 条 XHR |
| N306010 | 校外课程替代校内课程申请 | `/cjxfrdgl/cjxfrdsq_cxCjxfrdsq.html?doType=details` | ✅ | — |
| N151535 | 校内课程替代校内节点申请 | `/kcthgl/xskcthsq_cxXskcthIndex.html?sqlx=xnkcxfjd` | ✅ | ✅ 1 条 XHR |
| N151550 | 校外课程替代校内节点申请 | `/kcthgl/xskcthsq_cxXskcthIndex.html?sqlx=xwkcxfjd` | ✅ | ✅ 1 条 XHR |
| N100808 | 学生个人信息维护 | `/xsxxxggl/xsgrxxwh_cxXsGrxxxgIndex.html` | ✅ | ✅ 1 条 XHR |
| N253525 | 课程预选 | `/kcyx/kcyx_cxYxkcIndex.html?doType=details` | ✅ | — |
| N253512 | 自主选课 | `/xsxk/zzxkyzb_cxZzxkYzbIndex.html` | ✅ | — |
| N253513 | 筛除结果查询 | `/xsxk/tjxkyzb_cxSxResultTjxkYzb.html` | ✅ | ✅ 1 条 XHR |
| N100801 | 查询个人信息 | `/xsxxxggl/xsgrxxwh_cxXsgrxx.html` | ✅ | — |
| N105505 | 学籍预警查询 | `/xjyj/xjyj_cxXjyjIndex.html` | ✅ | ✅ 2 条 XHR |
| N105508 | 毕业审核结果核查 | `/bygl/bysh_cxByshjgHcIndex.html` | ✅ | ✅ 1 条 XHR |
| N214505 | 班级课表查询 | `/kbdy/bjkbdy_cxBjkbdyIndex.html` | ✅ | ✅ 6 条 XHR |
| N2151 | 个人课表查询 | `/kbcx/xskbcx_cxXskbcxIndex.html` | ✅ | ✅ 4 条 XHR |
| N2155 | 查询空闲教室 | `/cdjy/cdjy_cxKxcdlb.html` | ✅ | ✅ 4 条 XHR |
| N255010 | 选课名单查询 | `/xkcx/xkmdcx_cxXkmdcxIndex.html` | ✅ | — |
| N255720 | 重修课程查询 | `/cxkccx/cxkccx_cxCxkccxIndex.html` | ✅ | ✅ 1 条 XHR |
| N305005 | 学生成绩查询 | `/cjcx/cjcx_cxDgXscj.html` | ✅ | ✅ 2 条 XHR |
| N358105 | 考试信息查询 | `/kwgl/kscx_cxXsksxxIndex.html` | ✅ | ✅ 2 条 XHR |
| N4780 | 创新创业获得学分 | `/xmfzgl/xshdfzcx_cxXshdfzcxIndex.html` | ✅ | ✅ 1 条 XHR |
| N214555 | 辅修二学位课表打印 | `/kbdy2/fxzykbdy_cxFxzyKbdyIndex.html?kklxdm=03` | ✅ | ✅ 1 条 XHR |
| N219904 | 按条件查询上课情况 | `/design/viewFunc_cxDesignFuncPageIndex.html` | ✅ | ✅ 1 条 XHR |
| N255076 | 学生选课学分及退课情况查询 | `/xkcx/xkmdcx_cxXkxfhtkqkIndex.html` | ✅ | ✅ 1 条 XHR |
| N309106 | 平均学分绩点排名查询 | `/cjpmtj/cjpmtj_cxPjxfjdpmcxIndex.html` | ✅ | ✅ 1 条 XHR |
| N305516 | 学业预警处理查询 | `/xyyjjk/xyyjclcx_cxXyyjclcxxsIndex.html` | ✅ | — |
| N105515 | 学生学业情况查询 | `/xsxy/xsxyqk_cxXsxyqkIndex.html?echarts=1` | ✅ | ✅ 13 条 XHR |
| N105517 | 学生二学位学业情况查询 | `/xsxy/xsxyqk_cxXsfxxyqkIndex.html?flg=exw` | ✅ | — |
| N105518 | 微专业学业情况查询 | `/xsxy/xsxyqk_cxXsfxxyqkIndex.html?flg=ezy` | ✅ | — |
| N558020 | 学生成绩总表打印 | `/bysxxcx/xscjzbdy_cxXscjzbdyIndex.html` | ✅ | ✅ 1 条 XHR |
| N155015 | 教学日历查看 | `/jsjxrl/jsjxrl_cxJsjxrlCkIndex.html` | ✅ | ✅ 2 条 XHR |
| N153540 | 教学执行计划查看 | `/jxzxjhgl/jxzxjhck_cxJxzxjhckIndex.html` | ✅ | ✅ 6 条 XHR |
| N2154 | 学生课表查询（按周次） | `/kbcx/xskbcxZccx_cxXskbcxIndex.html` | ✅ | ✅ 1 条 XHR |
| N309110 | 历年成绩排名统计 | `/cjpmtj/cjpmtj_cxLnCjpmtjIndex.html` | ✅ | ✅ 1 条 XHR |
| N410510 | 教学信息反馈(限信息员) | `/jxxxygl/jxxxfk_cxJxxxfkIndex.html` | ✅ | ✅ 1 条 XHR |

---

## 3. 一次查询的通用骨架（以成绩为例）

1. `GET /xtgl/index_initMenu.html?jsdm=xs&_t=<ms>&echarts=1`（或直接跳到下一步，会话在即可）。
2. `GET /cjcx/cjcx_cxDgXscj.html?gnmkdm=N305005&layout=default` —— 页面外壳（HTML），带出 jqGrid、i18n 与页面脚本 `cxDgXscj.js`。
3. 页面脚本 `GET /cjcx/...js`、`GET /js/globalweb/comp/i18n/N305005_zh_CN.js`。
4. （可选）`POST /xtgl/zdpz_cxZdpzList.html?gnmkdm=N305005` → 动态列配置。
5. `POST /cjcx/cjcx_cxXsgrcj.html?doType=query&gnmkdm=N305005`，body 见 §4.3 → 成绩列表 JSON。
6. 点开某门课详情 → `POST /cjcx/cjcx_cxCjxqGjh.html?gnmkdm=N305005`（页面 `ckCjxqLink` 用 `$.showDialog(url, title, {data: map})` 发 **表单 POST**，body：`jxb_id`、`xnm`、`xqm`、`xh_id`、`kcmc`；过程成绩/明细 HTML 片段）。

**原生客户端接入的最短路径**：不打开页面外壳，直接第 5 步 POST（带 `Referer` 为对应页面即可）；但对 `cjcx_cxCjxqGjh.html` 这类“HTML 片段”接口仍需带上会话与正确参数。

---

## 4. 核心接口详解

> 表头说明：**方法 | 路径**（相对 `https://wfw.gdou.edu.cn/https://jw.gdou.edu.cn`，特殊注明者除外）；「实测」= 本次抓包/页面内补发确认过真实响应。

### 4.1 登录、会话与首页

| 方法 | 路径 | 参数 | 响应/说明 |
|---|---|---|---|
| GET | `/xtgl/login_slogin.html` | — | 会话探针。✅ 已验证 |
| POST | `/reAuthCheck/changeReAuthType.do` | 见 `JwNativeSession` | 二次认证方式切换 ✅ 已验证 |
| GET | `/dynamicCode/getDynamicCodeByReauth.do` | — | 二次认证动态码 ✅ 已验证 |
| POST | `/reAuthCheck/reAuthSubmit.do` | 见 `JwNativeSession` | 提交二次认证 ✅ 已验证 |
| GET | `/xtgl/index_initMenu.html?jsdm=xs&_t=<ms>&echarts=1` | `jsdm=xs` | 79 KB 框架页，内嵌 39 个 `clickMenu` 与 echarts；✅ |
| GET | `/xtgl/index_cxYhxxIndex.html?xt=jw&localeKey=zh_CN&_=<ms>&gnmkdm=index` | — | 3.2 KB JSON：当前用户信息 + 角色/权限；✅ |
| POST | `/xtgl/index_cxWdyy.html?localeKey=zh_CN&gnmkdm=index` | — | 2 字节（签到/未读？），✅ 无业务数据 |
| POST | `/xtgl/index_cxBczjsygnmk.html` | `gndm=<gnmkdm>` | `index_v5.js` 记录“本次使用功能模块”；无返回数据 |
| POST | `/xtgl/index_changeRole.html` | `jsdm=<角色>` | 切换角色（页内角色菜单），学生不需要 |
| GET | `/xtgl/init_cxBrowser.html` | — | 浏览器兼容性提示页 |

### 4.2 通用基础数据（下拉、字典、进度）

| 方法 | 路径 | 参数 | 响应/说明 |
|---|---|---|---|
| POST | `/xtgl/zdpz_cxZdpzList.html?gnmkdm=<N>` | `zd_fzdm=<N>-<key>` | 列配置 `{list:[{index,name,width,hidden,...}],sfszdgr}`；✅（N305005/N358105/N2155/N155015/N309106/N309110/N219904/N153540 等） |
| GET | `/xtgl/comm_cxZydmList.html?gnmkdm=<N>` | `jg_id`、`zyh_id` 或 `zyh_id_cx`、`njdm_id`、`_=<ms>` | 专业列表数组：`zyh_id,zyh,zymc,jg_id,jgmc,...`；✅ 3951 B |
| GET | `/xtgl/comm_cxZyfxList.html?gnmkdm=<N>` | `jg_id`、`zyh_id`、`bh_id`、`njdm_id`、`_` | 专业方向数组：`zyfx_id,zyfxmc,njdm_id,njmc,...`；✅ 1130 B |
| GET | `/xtgl/comm_cxBjdmList.html?gnmkdm=<N>` | `jg_id`、`zyh_id`、`njdm_id`、可选 `bh_id`、`_` | 班级数组：`bh_id,bh,bj,jg_id,jgmc,njdm_id,njmc,...`；✅ 2866 B |
| GET | `/xtgl/comm_cxJcsjList.html?lxdm=<dm>` | `lxdm=0036`（上课星期）、`0032`（教学模式）等 | 节次/字典下拉，来源 `zzxkYzb.js` |
| GET | `/xtgl/comm_cxNjPaged.html` / `comm_cxKkbmPaged.html` / `comm_cxXydmPaged.html` / `comm_cxZydmPaged.html` / `comm_cxBjdmPaged.html` | 分页版下拉（旧） | 被 `xkgl/common_query*Paged.html` 取代 |
| GET | `/xtgl/progress_cxProgressStatus.html?key=<key>` | `key=zmdy_print_processed_key`、`xscj_xxts_processed` 等 | 导出/打印进度轮询（`{status,...}`） |
| GET | `/xtgl/wjyl_cxWjyl.html` | 文件预览参数 | 附件预览（`jsjxrlck.js` 使用） |
| GET | `/xtgl/file_cxPlDownFile.html` | 批量下载 | 批量下载附件/压缩包 |
| GET | `/jxjhgl/common_cxKcJbxx.html?id=<kch_id>` | 课程 `kch_id` | 课程基本信息（弹窗 HTML 片段；多个页面复用） |
| GET | `/query/query_cxFckContent.html` | 方案/课程内容参数 | 课程大纲/课程内容弹窗 |
| GET | `/commonShow/show_cxMhpf.html` | POST 空 | 模糊匹配/评分小工具（页脚公共脚本调用） |
| GET | `/xsxxxggl/xsxxwh_cxXqm.html`、`cxXxqm.html` | — | 学期下拉 |

### 4.3 成绩

| 方法 | 路径 | 参数 | 响应/说明 |
|---|---|---|---|
| POST | `/cjcx/cjcx_cxXsgrcj.html?doType=query&gnmkdm=N305005` | **实测 body**：`xnm=2026&xqm=3&sfzgcj=&cxbkjgcj=&kcbj=&pkey=&_search=false&nd=<ms>&queryModel.showCount=15&queryModel.currentPage=1&queryModel.sortName=+&queryModel.sortOrder=asc&time=0` | jqGrid；✅ 有数据。参数含义：`xnm/xqm` 学期；`sfzgcj` 是否只看最高成绩；`cxbkjgcj` 是否查不及格；`kcbj` 课程标记（主修/辅修…）；`pkey` 分页键。**item 字段（实测全集）**：`kch,kch_id,kcmc,kcywmc,kcbj,jxb_id,jxbmc,xf,jd,jd1,jd2,bfzcj,cj,cjbdczr,cjbdsj,cjsfzf,czr,jsxm,kclbmc,kcxzdm,kcxzmc,khfsmc,ksxz,ksxzdm,xnm,xqm,xnmmc,xqmmc,xh,xh_id,xm,xb,xbm,njdm_id,njmc,zyh_id,zymc,jg_id,jgmc,bh,bh_id,bj,xjztdm,xjztmc,xslb,xz,sfzx,sfxwkc,sfdkbcx,sfkj,sfpk,ssfdyjghxm,xydsjghxm,tjrxm,tjsj,rwzxs,zxs,xfjd,xfjd1,xfjd2,kkbmmc,kklxdm,row_id` 及 `date/dateDigit/.../queryModel/totalResult/...` 模板键。`cj` 为总评（“97”），`bfzcj` 为百分制成绩，`jd/jd1/jd2` 绩点，`xf` 学分 |
| POST | `/cjcx/cjcx_cxDgXscj.html?doType=query&gnmkdm=N305005` | 同 jqGrid 通用 + `fromXh_id=`（查指定学生时）；页面默认查本人 | 与页面同 URL 的查询；✅ 两个入口均可用，可互为备选。页面外壳 `GET /cjcx/cjcx_cxDgXscj.html?gnmkdm=N305005&layout=default` |
| POST | `/cjcx/cjcx_cxCjxqGjh.html?gnmkdm=N305005` | **实测 body 字段**（页面 `ckCjxqLink` 发出，`$.showDialog` 底层对对象 data 发表单 POST）：`jxb_id=<教学班id>&xnm=<学年>&xqm=<学期码>&xh_id=<学生hash>&kcmc=<课名>`；客户端按这五个字段传 | 成绩详情（过程/期末构成）HTML 片段（`#subtab` 表格或 JSON）；✅ 已验证 |
| POST | `/cjcx/cjcx_cxXsgrcjDetail.html?gnmkdm=N305005` | 同上（`jxb_id/xnm/xqm/xh_id/kcmc`） | 成绩明细（同样是表单 POST） |
| GET | `/cjcx/cjcx_cxCjxqView.html` | 同上 | 成绩详情视图 |
| GET | `/cjcx/cjcx_cxCjjfxq.html` | 同上 | 成绩绩点详情 |
| GET | `/cjcx/cjcx_cxBcxscjmxdx.html`、`/cjcx/cjcx_plgxBkxscj.html` | — | 不及格成绩明细 / 批量修改 |
| POST/GET | `/cjcx/cjcx_cxXmblbzlist.html`、`/cjcx/cjcx_cxXsxftj.html`、`/cjcx/cjcx_cxXxCount.html`、`/cjcx/cjcx_cxKctkxnxqView.html`、`/cjcx/cjcx_xxtsjzXscj.html`、`/cjcx/cjcx_sjtbXscj.html`、`/cjcx/cjcx_cxDrXscjcxView.html`、`/cjcx/cjcx_cxDrxssbExcel.html`、`/cjcx/cjcx_cxTyxmList.html`、`/cjcx/cjcx_dyList.html`、`/cjcx/cjcx_bjdyBjcjWord.html`、`/cjcx/cjcx_dcListByXs.html`、`/cjcx/cjcx_jmclView.html`、`/cjcx/cjcx_cxZmdyView.html`、`/cjcx/cjcx_xgXnxqView.html`、`/cjcx/cjcx_cjqr.html`、`/cjcx/cjcx_cxSendMessage.html`、`/cjcx/cjcx_cxSendMessage2.html`、`/cjcx/cjcx_cxDeleteXslsmxxx.html` | 见脚本 `cxDgXscj.js` | 统计/证明/导出/教师端维护等外围接口，多数对学生无实际入口 |
| POST | `/bysxxcx/xscjzbdy_cxXscjzbdyIndex.html?doType=query&gnmkdm=N558020` | **实测 body**：仅 jqGrid 通用 6 项（无业务参数） | 成绩总表打印列表；✅ items[0] 字段：`bh,bh_id,bynf,bynjmc,byrq,cjjglx,cjsm,cjzsm,dqszj,firstxqmfo...`（总表打印/学分明细） |
| GET | `/bysxxcx/xscjzbdy_cxXscjzbdyIndex.html?gnmkdm=N558020&layout=default` | — | 页面（45 KB） |

**成绩总表打印相关（`cxXscjzbdyIndexXs.js` / `cxXscjzbdyFunc.js`）**：`xscjzbdy_dyXscjzbView.html?dyly=`（打印视图）、`xscjzbdy_dyList.html`、`xscjzbdy_dyListxszm.html`、`xscjzbdy_cxXsCount.html`、`xscjzbdy_cxXsDzyxCount.html`、`xscjzbdy_cxXspjztb.html`、`xscjzbdy_cxSfczbjgxs.html`、`xscjzbdy_cxGswjlx.html`、`xscjzbdy_cxSfkdycjd.html`、`xscjdyzdcs_cxXssfkdycjd.html`、`xscjzbdy_qxkzView.html`、`xscjzbdy_qxkzBc.html`、`xscjzbdy_cxDownLoadByIdIndex.html?id=`、`xscjzbdy_dyZgkydxList.html`，以及缴费 `paycenter/paycenter_cxPayMessage.html`、`paycenter_payRedirectCloud.html`、`paycenter_cxPayResultById.html`。

### 4.4 考试

| 方法 | 路径 | 参数 | 响应/说明 |
|---|---|---|---|
| POST | `/kwgl/kscx_cxXsksxxIndex.html?doType=query&gnmkdm=N358105` | **实测 body**：`xnm=2026&xqm=3&ksmcdmb_id=&kch=&kc=&ksrq=&kkbm_id=&_search=false&nd=<ms>&queryModel.showCount=15&queryModel.currentPage=1&queryModel.sortName=+&queryModel.sortOrder=asc&time=0` | jqGrid；✅ 有考试数据。`ksmcdmb_id` 考试名称代码，`kch` 课程号，`kc` 课程名，`ksrq` 考试日期，`kkbm_id` 开课部门。**item 字段（实测）**：`xh_id,xh,xm,xb,bj,xnm,xnmc,xqm,xqmmc,xqmc(校区),kch,kcmc,jxbmc,jxbzc,xf,ksmc,sjbh,ksfs(闭卷),khfs(考试),kssj("YYYY-MM-DD(HH:mm-HH:mm)"),cdbh,cdmc,cdjc,cdxqmc,kkxy,jgmc,zymc,njmc,pycc,sksj(上课时间串),jsxx(“工号/姓名”),zxbj,cxbj,jxdd,row_id,totalresult` |
| POST | `/kwgl/kscx_cxXsksxxIndex.html?doType=query&gnmkdm=N358110` | 同上 | 同一接口另一菜单码（可作为备选入口）；✅ 已验证 |
| POST | `/kwgl/kscx_cxXsksxx.html?doType=query&gnmkdm=N358105` | 同上 | 旧版/备用列表（可作为备选入口）；✅ 已验证 |
| POST | `/kwgl/kscx_cxWpkskcList.html?doType=query` | jqGrid 通用 | 未排考课程列表（`cxXsksxxIndex.js`） |

### 4.5 课表（个人 / 按周 / 班级 / 辅修二学位 / 培养方案来源）

| 方法 | 路径 | 参数 | 响应/说明 |
|---|---|---|---|
| POST | `/kbcx/xskbcx_cxXsgrkb.html?gnmkdm=N2151` | **实测 body**：`xnm=2026&xqm=3&kzlx=ck&xsdm=&kclbdm=&kclxdm=` | 个人课表（桌面版，最全）；✅ 返回 40.6 KB，`kbList` 有数据。**顶层键**：`qsxqj,xsxx,sjkList[],sjfwkg,xqjmcMap,xskbsfxstkzt,rqazcList[],kbList[],xsbjList[],zckbsfxssj,sfxkkg,djdzList[],kblx,sfxsd,jfckbkg,xqbzxxszList[],xkkg,sxgykbbz,jxhjkcList[],xnxqsfkz`。`xsxx`：`BJMC,XNMC,KXKXXQ,XKKGXQ,XKKG,ZYH_ID,XH_ID,XH,XQMMC,JFZT,XM,XQM,XNM,NJDM_ID,KCMS,ZYMC`。**`kbList[]` 字段（实测全集）**：`cd_id,cdbh,cdlbmc,cdmc,cxbj,jc,jcor,jcs,jgh,jgh_id,jxb_id,jxbmc,jxbsftkbj,jxbzc,jxms,kcbj,kch,kch_id,kclb,kclbmc,kcmc,kcxszc,kcxz,kczxs,khfsmc,kklxdm,kkzt,ksfsmc,lh,pkbj,pkzxs,px,rk,sfjf,sfkckkb,sxbj,xf,xkrs,xm,xnm,xqdm,xqh_id,xqj,xqjmc,xqm,xqmc,xsdm,xslxbj,zcd,zcmc,zfjmc,zhxs,zxs,zyfxmc,zyhxkcbj,zzmm,zzrl,oldjc,oldzc` 及模板键。`zcd` 是周次位掩码字符串（如 `5-7周(单),8-13周` 是 `zcmc`），`jcs/jcor/jc` 节次，`xqj` 星期，`sfkckkb` 是否可查 |
| POST | `/kbcx/xskbcxMobile_cxXsKb.html?gnmkdm=N2154` | **实测 body**：`xnm=2026&xqm=3&zs=1&kblx=1&doType=app&xh=`；**客户端口径**：`?sf_request_type=ajax`，body `xnm&xqm&kzlx=ck` | 按周次课表（移动端）；✅ 有课学期返回 12.7 KB；无课学期返回空 `kbList:[]`。比桌面多 `xqjmcMap`、`rqazcList[{xqj,xqjmc,rq}]`（每周一至周日对应日期，校历）、`zs`、`kblx`、`sfxsd`。`kbList` 字段与上表一致 |
| POST | `/kbcx/xskbcxMobile_cxZc.html` | `xnm&xqm&kzlx=ck` | 校历（每周一段日期）；✅ 已验证 |
| GET | `/kbcx/xskbcxMobile_cxXskbcxIndex.html`、`/kbcx/xskbcx_cxXskbcxIndex.html?gnmkdm=N2151&layout=default`、`/kbcx/xskbcxZccx_cxXskbcxIndex.html?gnmkdm=N2154&layout=default` | — | 三个课表页面外壳（移动/桌面/按周） |
| POST | `/kbdy/bjkbdy_cxKbzdxsxx.html?gnmkdm=N214505`（班级课表）/ `N214555`（辅修二学位）/ `N2151` | **实测 body**：`kbzl=bj&doType=query` 或 `kbzl=xscx&doType=query` 或 `kbzl=exw&doType=query` | **返回列定义数组** `[{"ZDM":"sj","SFXS":"1","ZDMC":"时间"},{"ZDM":"cd",...,"场地"},...]`（不同 `kbzl` 返回列配置或课表数据：`kbzl=exw` 实测返回列定义 681 B）。课表数据由页面按所选班级/学期再查 |
| POST | `/kbdy/bjkbdy_cxZcxx.html`、`/kbdy/bjkbdy_cxXnxqsfkz.html` | — | 周次信息 / 学期是否可查（`bjkbdy.js`） |
| GET | `/kbdy/bjkbdy_cxBjkbdyIndex.html?gnmkdm=N214505&layout=default` | — | 班级课表页（372 KB，主要内嵌班级/专业下拉与硬编码 33 栋楼） |
| GET | `/kbdy2/fxzykbdy_cxFxzyKbdyIndex.html?kklxdm=03&gnmkdm=N214555&layout=default` | `kklxdm=03` | 辅修二学位课表页（57 KB） |
| POST | `/kbdy2/fxzykbdy_cxFxzyKbdyTjkbList.html`、`/kbdy2/fxzykbdy_cxDcExcelFxzykb.html`、`/kbdy2/fxzykbdy_ylFxzykbdyIndex.html` | — | 辅修课表推荐/导出/预览 |
| POST | `https://wfw.gdou.edu.cn/xssygl/sykbcx_cxSykbcxxsIndex.html?doType=query&gnmkdm=N2151`（**wfw 直连，不带 jw 前缀**） | body 同个人课表：`xnm=2026&xqm=12&kzlx=ck&xsdm=&kclbdm=&kclxdm=` + jqGrid 通用 | 培养方案课表（学生来源）；✅ 返回 `items:[]`（当前无数据） |
| POST | `https://wfw.gdou.edu.cn/jssygl/sykbcx_cxKfxSykbcxIndex.html?doType=query&gnmkdm=N704551`（wfw 直连） | 同上 | 培养方案课表（教师来源）；✅ 返回字符串 `"没有访问权限!"` |
| POST | `/jssygl/sykbcx_dcKfxSykbList.html` | — | 上述培养方案课表的导出（`xskbcx.js`） |
| GET | `/jsjxrl/jsjxrl_cxJsjxrlckView.html?jxb_id=`、`/jsjxrl/jsjxrl_cxJsjxrlView2.html?jxb_id=` | 教学班 `jxb_id` | 从课表点进“教学日历查看”（学生可见） |

**班级课表导出/打印（`bjkbdy.js`）**：`bjkbdy_cxDcExcelBjkb.html`（`?doType=manySheet|one`、`?exceltopdf=1`）、`bjkbdy_plscgzpdfBjkb.html?doType=table`、`bjkbdy_shcpdfBjkb.html?doType=both|list`、`bjkbdy_cxDcExcelBjkblb.html`、`bjkbdy_cxDcExcelZckb.html`、`bjkbdy_cxDcExceldkb.html`、`bjkbdy_cxDcExcelxqkb.html`、`bjkbdy_cxDcExcelzxBjkb.html`、`bjkbdy_cxDcExcelSlhlBjkb.html`、`bjkbdy_cxDcExcelQxkb10966.html`、`bjkbdy_cxDcQxkb.html`、`bjkbdy_cxDcZjjczykb.html`、`bjkbdy_cxDcZjjczykbpdf.html`、`bjkbdy_cxDcQxBjkb.html`、`bjkbdy_cxPldcBjkb.html`、`bjkbdy_cxScdkb.html`。

### 4.6 空闲教室（`cdjy`）

| 方法 | 路径 | 参数 | 响应/说明 |
|---|---|---|---|
| GET | `/cdjy/cdjy_cxKxcdlb.html?gnmkdm=N2155&layout=default` | — | 查询页（77 KB），校区下拉来源；客户端可 GET 它取校区选项 |
| POST | `/cdjy/cdjy_cxKxcdlb.html?doType=query&gnmkdm=N2155` | jqGrid 通用 + `xnm,xqm,xqh_id,cdlb_id,cdejlb_id,qszws,jszws,cdmc,cd_id,lh,jyfs,cdjylx,zcd,xqj,jcd,sfkjy,sfbhkc` 等（`kxcdlb.js` 的 `map`） | 空教室列表；`zcd` 是周次位掩码（`Σ 2^(周-1)`），`xqj` 星期逗号串如 `1,3,5`，`jcd` 节次位掩码，`lh` 楼栋代码（JXLDM，一栋一查） |
| GET | `/cdjy/cdjy_cxXqjc.html?xqh_id=1&xnm=2026&xqm=3&gnmkdm=N2155` | `xqh_id,xnm,xqm` | 校区节次/楼栋基础信息：`{lhList:[{XQH_ID,JXLDM,JXLMC},...], ...}`；✅ 2.1 KB |
| GET | `/cdjy/cdjyMobile_cxXqlhList.html` | `xqh_id=` | 按校区取楼栋 `[{JXLDM,JXLMC}]`（客户端已接入；移动端页面真实调用） |
| POST | `/cdjy/cdjy_cxKtjc.html` | `xqh_id,xnm,xqm` | 空教室/开课统计（`kxcdlb.js`） |
| POST | `/cdjy/cdjy_cxDateInforma.html` | `zcd,xqj,xnm,xqm` | 所选周次/星期对应日期串（特定学校分支） |
| GET | `/query/query_cxEjjxcdlbList.html?sscdlb_id=01&cdyysfkj=1&gnmkdm=N2155` | `sscdlb_id,cdyysfkj` | 二级场地类别下拉；✅ 返回 `[]`（当前无数据） |
| POST | `/cdjy/cdjy_cxKxcdlb.html?gnmkdm=N2155&doType=rqfw` | `selectedDay,selectedXnxq` | 某校区“今日是否开放借用”判断（仅 SCDXHXLCYXY 分支） |
| GET/POST | `/cdjy/cdjy_cxViewCdjy.html?ywlyb_id=`、`/cdjy/cdjy_cxQtlb.html`、`/cdjy/cdjy_cxCdsfjy.html`、`/cdjy/cdjy_cxFjsfbt.html`、`/cdjy/cdjy_cxIn24hours.html`、`/cdjy/cdjy_cxAtyycdSchedule.html`、`/cdjy/cdjy_cxRkbjgwhDiv.html`、`/cdjy/cdjy_cxSfkfyuy.html`、`/cdjy/cdjy_tjKxcd.html`、`/cdjy/cdjy_cxDcKxcdlb.html` | — | 借教室/调停课相关外围接口（学生端不使用） |

### 4.7 学籍与个人信息

| 方法 | 路径 | 参数 | 响应/说明 |
|---|---|---|---|
| GET | `/xsxxxggl/xsxxwh_cxCkDgxsxx.html?gnmkdm=N100801` | — | **学生基本信息页（当前登录学生学籍 JSON）**：键同 `ckXsxx.js` 学籍卡的 `col_*` 字段（`xh,xm,jg_id,zyh_id,bh_id,njdm_id,rxrq` 等，`*_id` 实际给名称）；✅ 学生档案同步的推荐来源。⚠️ 页面脚本实为 `POST` 同路径，body `xh_id&xh_id_code&fromXh_id&xnm&xqm`（用于查看他人）；学生本人用 GET 无参亦返回自己的数据，若 GET 失效可改 POST 带学号 |
| GET | `/xsxxxggl/xsgrxxwh_cxXsgrxx.html?gnmkdm=N100801&layout=default` | — | 学籍信息页（82 KB）；加 `&ckfa=1` 为学籍卡查看；✅ |
| GET | `/xsxxxggl/xsgrxxwh_cxXsGrxxxgIndex.html?gnmkdm=N100808&layout=default` | — | 学生个人信息维护页（46 KB） |
| POST | `/xsxxxggl/xsxxwh_cxXsxgsqList.html?pkey=&gnmkdm=N100808` | jqGrid 通用（`pkey` 分页键） | 信息修改申请列表；✅ `items:[]` |
| GET | `/xsxxxggl/xsxxwh_cxXqm.html`、`/xsxxxggl/xsxxwh_cxXxqm.html` | — | 学期下拉 |
| GET | `/xsxxxggl/xsxxwh_cxBjxxList.html`、`xsxxwh_cxViewKbzg.html`、`xsxxwh_cxBcQrbyzp.html` | — | 班级信息/课表相关/补充确认（`ckXsxx.js`） |

**“学生信息查看”子项（`ckXsxx.js`，从学生一览点进去的档案页）**：`xsxxxggl/xsxxwh_cxDjksxx.html?xh_id=&fromXh_id=`（等级考试）、`xsxxwh_cxFxzyxx.html`（辅修专业）、`xsxxwh_cxWzyxx.html`（微专业）、`xsxxwh_cxXsjtcy.html`（家庭成员）、`xsxxwh_cxXsxkxx.html`（选课信息）、`xsxxwh_cxXsxnjd.html`（学年鉴定）、`xsxxwh_cxXsxxjl.html`（学习经历）、`xsxxwh_cxZxzyxx.html`（主修专业）、`xsjcgl/jlxxwh_getXsJlxx.html?xh_id=&fromXh_id=`（奖励）、`xsjcgl/xscfxxwh_getXsCfxx.html`（处分）、`xyyjgl/xyyj_cxXsbyjcbIndex.html?xh_id=`、`xyyjgl/xyyj_cxXsxyxxLbIndex2.html?xh_id=`、`xjyd/xjydsq_cxXjydsq.html?doType=query&shzt=3&xh_id=&fromXh_id=`（学籍异动）、`pyfagl/pyfaxxck_dyPyfaxx.html?id=`（培养方案）。

**个人信息维护提交类（`cxXsGrxxxgIndex.js`，写接口仅列出未调用）**：`xsgrxxwh_xgXsgrxx.html`、`xsgrxxwh_xgBcXsgrxx.html?sqzt=0|1`、`xsgrxxwh_xgBcXsgrxxTwo.html`、`xsgrxxwh_scXsxxXgsq.html?xsxxxgsq_id=`、`xsgrxxwh_cxXsgrxxNum.html`、`xsgrxxwh_cxShxxCount.html`、`xsgrxxwh_cxTjXsgrxx.html`、`xsgrxxwh_cxSameXsxxsqCount.html`、`xsxxwh_cxXsxxxgzd.html`、`xsxxwh_cxCkScfj.html?xsxxxgsq_id=`、`xsxxwh_cxXzScfj.html?xsxxxgsq_id=`、`xsgrxxwh_cxXsbyxxqr.html?xh_id=`、`combbdy/combbdy_cxGsxzView.html`。

### 4.8 学业情况、排名、毕业审核、学籍预警

| 方法 | 路径 | 参数 | 响应/说明 |
|---|---|---|---|
| GET | `/xsxy/xsxyqk_cxXsxyqkIndex.html?echarts=1&gnmkdm=N105515&layout=default` | — | 学生学业情况页（960 KB，内嵌培养方案节点树与 GPA 图数据）；✅ |
| POST | `/xsxy/xsxyqk_cxJxzxjhxfyqKcxx.html?gnmkdm=N105515` | **实测 body**：`fromXh_id=&xfyqjd_id=<节点ID>&xh_id=<学号>`；其他课程节点（`xfyqjd_id=qtkcxfyq`）追加 `cjlrxn=2026&cjlrxq=3&bkcjlrxn=2026&bkcjlrxq=3&xscjcxkz=0&cjcxkzzt=0&cjztkz=0&cjzt=` | 某节点**已修/已选课程** JSON 数组；✅ 多节点。元素大写键：`KCH_ID,KCMC,JHXF,XDZT,XNM,KCLBDM,JYXDXNM,ZYZGKCBJ,KCYWMC,XSXXXX,CJXNMC,KCXZMC,XNMC,CJXQMC,CJ,KCLBMC,XF,MAXCJ,KCH,KCZT,XQMMC,JYXDXNMC,XQM,SFJHKC,JYXDXQMC,JD,KCZYXXS,JYXDXQMC` 等；`XDZT=4` 表示通过，`CJ` 为成绩（“良好”/“97”），`JD` 绩点 |
| POST | `/xsxy/xsxyqk_cxJxzxjhxfyqFKcxx.html?gnmkdm=N105515` | `fromXh_id=&xfyqjd_id=<节点ID>&xh_id=` | 某节点**未修课程**数组；✅ 2 KB。键同上，另有 `KCGSMC`（课程归属名称）、`KCZT` 等 |
| POST | `/xsxy/xsxyqk_cxJxzxjhxfyqKcxxForfx.html` | 同 `Kcxx` | 辅修/微专业培养方案节点课程（N105517 二学位 `flg=exw`、N105518 微专业 `flg=ezy` 共用一个页面 `xsxyqk_cxXsfxxyqkIndex.html`） |
| GET/POST | `/xsxy/xsxyqk_cxKcxdxx.html`、`/xsxy/xsxyqk_cxXsKcthSq.html`、`/xsxy/xsxyqk_cxDgshCjxfrdxx.html`、`xsxyqk_cxXwtdView.html`、`xsxyqk_cxJdtdView.html`、`xsxyqk_cxShowGpaView.html`、`xsxyqk_cxShowJqPjfView.html`、`xsxyqk_cxZgzsInfo.html`、`xsxyqk_sqbBysqbSubmit.html` | 弹窗/写接口 | 课程修读信息、课程替代/学分认定/校外课认定/节点替代查看、GPA、成绩单打印/毕业申请提交（写）；`xsxyqk_sqbBysqbSubmit.html` 返回 PDF 路径 |
| POST | `/cjpmtj/cjpmtj_cxPjxfjdpmcxIndex.html?doType=query&gnmkdm=N309106` | **paramMap**：`qsXnxq,zzXnxq`（起止学年学期），`cjxzm`（成绩性质码），`tjfw`（统计范围），`cjbjArr`（成绩标记，逗号串） + jqGrid | 平均学分绩点排名（jqGrid）；页面 `GET ...cxPjxfjdpmcxIndex.html?gnmkdm=N309106&layout=default`；打印 `POST /cjpmtj/cjpmtj_dyPjxfjdzm.html`（+ 进度 key `zmdy_print_processed_key`） |
| POST | `/cjpmtj/cjpmtj_cxLnCjpmtjIndex.html?doType=query&gnmkdm=N309110` | **paramMap**：`xnm,xqm,jg_id,njdm_id,zyh_id,bh_id,xsbj,xh,tjlx,tjkssj,sfzx,xjzt,sy_id,sq_id,zyfx_id,sfyxj,xslbdm` + jqGrid | 历年成绩排名统计；其他 `cjpmtj_cxLncjPmtj.html`、`cjpmtj_cxXsCount.html`、`cjpmtj_dcLnCjpmsj.html`、`cjpmtj_dyJfzmView.html`、`cjpmtj_dyList.html`、`cjpmtj_zmdyCjpm.html`、`cjpmtj_cxDlzycheck.html` |
| GET | `/bygl/bysh_cxByshjgHcIndex.html?gnmkdm=N105508&layout=default` | — | 毕业审核结果核查页（44 KB） |
| POST | `/bygl/bysh_cxByshjgHcIndex.html?gnmkdm=N105508` | **实测 body**：`bynd=<毕业年份>&doType=query` | 毕业审核结果；只传 `doType=query` 无 `bynd` 时返回 `null`/极短（4 B）。反馈提交：`POST /bygl/bysh_tjByhcfkxx.html`（写） |
| GET | `/xjyj/xjyj_cxXjyjIndex.html?gnmkdm=N105505&layout=default` | — | 学籍预警查询页（54 KB） |
| POST | `/xjyj/xjyj_cxXjyjjdlb.html?gnmkdm=N105505`（可 `?id=<xh_id>`） | **实测 body**：`jg_id=<学院代码>&njdm_id=<年级代码>&zyh_id=<专业代号>` | 学籍预警节点列表；✅ 请求已抓到（响应较慢，抓包时未落盘）。`cxXjyj.js` 的 `paramterMap` 即上述三项 |
| GET | `/xyyjjk/xyyjclcx_cxXyyjclcxxsIndex.html?gnmkdm=N305516&layout=default` | — | 学业预警处理结果页（42 KB；加载无 XHR，数据在页面 HTML 内） |

**学籍预警的“重修课程”片段**：`cxXjyj.js` 还调用 `xjyj` 模块的节点详情/重修课程接口（见 §5 `xjyj/` 分组）。

### 4.9 教学执行计划与教学日历

| 方法 | 路径 | 参数 | 响应/说明 |
|---|---|---|---|
| GET | `/jxzxjhgl/jxzxjhck_cxJxzxjhckIndex.html?gnmkdm=N153540&layout=default` | — | 教学执行计划查看页（65 KB） |
| POST | `/jxzxjhgl/jxzxjhck_cxJxzxjhckIndex.html?doType=query&gnmkdm=N153540` | **实测 body**：`jg_id=<学院代码>&njdm_id=<年级代码>&dlbs=&zyh_id=<专业代号>&currentPage_cx=&_search=false&nd=<ms>&queryModel.showCount=15&queryModel.currentPage=1&queryModel.sortName=+&queryModel.sortOrder=asc&time=0`（`paramMap_jxzxjh`：`jg_id,njdm_id,dlbs,zyh_id,currentPage_cx`） | jqGrid；**响应较慢（实测 >5 s，甚至超出常见抓包等待窗口；页面网格最终能渲染出数据）**。**返回字段（页面网格实测 colModel）**：`jxzxjhxx_id,zyh_id,njdm,fjlj,njmc,zyh,zymc,dlbs(大类标识:专业),rwbj(任务标记:班级),jhrs(计划人数),xqh_id,xqmc(校区),kcs(课程数),zyfxgs(专业方向个数),bjgs(班级个数),zdxf(最低毕业学分),bsfxf(不收费学分),dektxf(第二课堂学分),fxxf(辅修学分),ezyxf(二专业学分),exwxf(二学位学分),xz(学制),syxw(授予学位),xkzylb(学科专业类别),ytzgxk(依托主干学科),pymb(培养目标),pyyq(培养要求),hxkc(核心课程),jxtskc(教学特色课程),sm(说明),*_yw(对应英文)`；主键 `jxzxjhxx_id` |
| POST | `/jxzxjhgl/jxzxjhkcxx_cxJxzxjhkcxxIndex.html?doType=query` | **paramMap_jxzxjhkc**：`jyxdxnm,jyxdxqm,yxxdxnm,yxxdxqm,shzt,kch,jxzxjhxx_id,xdlx` | 执行计划下的课程列表（页面 `jxzxjhkcxx_cxJxzxjhkcxxIndex.html`） |
| POST | `/kkqkcx/kkqkcx_cxKcxsxxGJH.html`（**wfw 直连** `https://wfw.gdou.edu.cn/kkqkcx/...?gnmkdm=N153540`） | 空 body（POST） | 开课/课程学时信息；✅ 1651 B 数组（每个元素含 `xsdm,xsmc` 等） |
| GET/POST | `/jxzxjhgl/jxzxjhck_cxJxzxjhxdyqIndex.html`、`jxzxjhck_dcJxzxjhckIndex.html`（导出）、`jxzxjhxxwh_cxZyfxxx.html`、`jxzxjhxxwh_cxBjxx.html`（专业方向/班级弹窗，点击 `kcs`/`bjgs` 单元格）、`jxzxjhxxwh_cxDyJxzxjhxx.html`、`kckgl/kcdgsq_cxFjxx.html`（大纲附件） | — | 执行计划外围（`jxzxjhck.js`） |
| GET | `/jsjxrl/jsjxrl_cxJsjxrlCkIndex.html?gnmkdm=N155015&layout=default` | — | 教学日历查看页（51 KB） |
| POST | `/jsjxrl/jsjxrl_cxJsjxrlCkIndex.html?doType=query&gnmkdm=N155015` | **实测 body**：`xnm=2026&xqm=3&xqh_id=&jg_id=&kcmc=&jxbmc=&jgh=&lrzt=&_search=false&nd=<ms>&queryModel.showCount=15&queryModel.currentPage=1&queryModel.sortName=jxb_id+&queryModel.sortOrder=asc&time=0`（`paramMap` 即前 8 项） | jqGrid；✅ 13.5 KB，有数据。**item 字段**：`jsjxrl_id,jxb_id,jxbmc,jxbzc,jxdd,kch,kch_id,kcmc,kklxdm?→kkbm_id,kkxy,kkztmc,xf,xm(教师名),jsxm,jgh,jgh_id,jsbm,sksj,zhxs,zxs,qsz,zzz,xnm,xqm,xnmc,xqmmc,xqh_id,xqmc,lrzt,lrztmc,lrjsxx,sfhbsk,sfpxbsk,sfxzbsk,row_id,date...` |
| GET/POST | `/jsjxrl/jsjxrl_cxFjxx.html`（附件）、`jsjxrl_dcList.html`、`jsjxrl_dcList1.html`（导出）、`jsjxrl_pldcJxrlForWord.html?gnmkdm=`、`jsjxrl_plxzFj.html`、`jsjxrl_pljaxzFj.html`、`jsjxrl_sjcjdc.html`、`jsjxrl_scjxrlJxrl.html`、`jsjxrl_scjxrlJxrlForWord.html?gnmkdm=`、`jsjxrl_scjxrlpdfJxrl.html`、`jsjxrl_cxJsjxrlView.html?jsjxrl_id=`、`jsjxrl_cxViewJsjxrl.html?jsjxrl_id=` | — | 附件下载/上传、导出 Word/PDF、日历详情视图（`jsjxrlck.js`） |

### 4.10 选课 / 预选 / 筛除结果 / 选课名单 / 学分退课 / 重修课程

| 方法 | 路径 | 参数 | 响应/说明 |
|---|---|---|---|
| GET | `/kcyx/kcyx_cxYxkcIndex.html?doType=details&gnmkdm=N253525&layout=default` | — | 课程预选页（44 KB） |
| POST | `/kcyx/kcyx_cxYxkcListIndex.html` | **paramMap**：`xkxnm,xkxqm,kkbm_id,kclbdm,kcdmmc,jsghxm,sfkxk,sfktk,zyxz,yxlym,njdm_id,zyh_id,zyfx_id,jg_id,bh_id,xbm,xsbj,xslbdm,pyccdm,doType=query` + jqGrid | 预选课程池 |
| POST | `/kcyx/kcyx_cxYxkcChoosed.html`、`kcyx_cxYxkcSaveOrder.html`、`kcyx_cxOpenMkOrNot.html`、`kcyx_cxYdjcPage.html?mkids=`、`kcyx_tuikScYxkc.html`、`kcyx_xkBcYxkc.html`、`kcyx_xkBcYxkcPl.html` | 写/弹窗（`xskcyx.js`） | 已预选、保存志愿顺序、是否开放、预定教材、退选、保存/批量保存 |
| GET | `/xsxk/zzxkyzb_cxZzxkYzbIndex.html?gnmkdm=N253512&layout=default` | — | 自主选课页（46 KB，加载无 XHR，交互时按条件请求） |
| POST | `/xsxk/zzxkyzb_cxZzxkYzbDisplay.html`、`/xsxk/zzxkyzb_cxZzxkYzbChoosed.html` | — | 可选课面板 / 已选面板（HTML 片段） |
| GET | `/xkgl/common_queryKkbmPaged.html?localeKey=zh_CN`、`/xkgl/common_querySkjcList.html`、`/xkgl/common_queryNjPaged.html`、`/xkgl/common_queryXyPaged.html?localeKey=&jg_id=`、`/xkgl/common_queryZyPaged.html?localeKey=&zyh_id=`、`/xkgl/common_queryZyfxPaged.html`、`/xkgl/common_queryBjPaged.html`、`/xkgl/common_queryXquListPaged.html`、`/xkgl/common_queryYquListPaged.html`、`/xkgl/common_queryKclbListPaged.html`、`/xkgl/common_queryKcxzPaged.html`、`/xkgl/common_queryKcgsPaged.html`、`/xkgl/common_queryKczPaged.html`、`/xkgl/common_querySkjcList.html` | `localeKey` 及父级 `jg_id/zyh_id/...` | 自主选课筛选条件的分页字典（开课部门/节次/年级/学院/专业/方向/班级/校区/园区/课程类别/修读性质/课程归属/课程性质等）；来源 `zzxkYzb.js` |
| POST | `/xsxk/zzxkyzb_cxTbXspjzt.html`、`/xsxk/zzxkyzb_cxXspkqkqr.html`（`xnm,xqm`）、`/xsxk/zzxkyzb_cxBcxspkqkqr.html`、`/xsxk/zzxkyzb_cxYinxyixxfByKklxdm.html`（`xkkz_id,kklxdm,zyh_id`）、`/xsxk/zzxkyzb_cxYinxyixxfView.html`、`/xsxk/zzxkyzb_cxKcsfblhk.html`、`/xkgzsz/jbxkgzsz_cxJbxkgzsz.html?xkkz_id=&kklxdm=`、`/xsxk/zzxkyzb_cxZzxkyzbLnyhxf.html`（`kklxdm`） | — | 选课检查/学分要求/选课规则（弹窗或写操作，谨慎调用） |
| GET | `/xsxk/tjxkyzb_cxSxResultTjxkYzb.html?gnmkdm=N253513&layout=default` | — | 筛除结果查询页（45 KB） |
| POST | `/xsxk/tjxkyzb_cxSxResultTjxkYzb.html?doType=query&gnmkdm=N253513` | **实测 body**：仅 jqGrid 通用，`queryModel.showCount=1500` | 筛除结果；✅ `items:[]` |
| GET | `/xkcx/xkmdcx_cxXkmdcxIndex.html?gnmkdm=N255010&layout=default` | — | 选课名单查询页（59 KB，加载无 XHR） |
| POST | `/xkcx/xkmdcx_cxXkmdcxIndex.html?doType=query` | **paramMap（学生端）**：`xnm,xqm,xb_id,kkxy_id,kclbdm,kcxzmc,kch,kklxdm,kkzt,jxbmc,jsxx,kcgsdm,xdbj,fxbj,cxfs,sy_id,sq_id,cxbj,zxbj,fxlx,kcfl_cx,sfzbh_kcflsj,cxlx,zyfx_id,xklc,sfytb,xkly`（`cxlx=fx` 时加 `sfjf`；非学生视角再带 `xh,xbm,xqh_id,jg_id,xy_xb_id,njdm_id,zyh_id,bh_id,xjzt,ms,xsdm,xslbdm,sfzx,cdlb_id,xsbjs,ccdm,sfxkbj,jcytbj`） | 选课名单（jqGrid）；弹窗 `xkmdcx_cxXsbjView.html`、`xkgl/common_cxKcxxModel.html`（`kch_id`）、`xkcx/xkmdcx_cxXsxfInfo.html`（选课学分提示） |
| GET | `/xkcx/xkmdcx_cxXkxfhtkqkIndex.html?gnmkdm=N255076&layout=default` | — | 选课学分及退课情况页（47 KB） |
| POST | `/xkcx/xkmdcx_cxXkxfhtkqkIndex.html?doType=query&gnmkdm=N255076` | **实测 body**：`xnm=2026&xqm=12&_search=false&nd=<ms>&queryModel.showCount=10000&queryModel.currentPage=1&queryModel.sortName=xnmc%2Cxqmc%2Ckch+&queryModel.sortOrder=asc&time=0`（`paramMap` 只有 `xnm,xqm`） | jqGrid；✅ 535 B。**item 字段**：`xh_id,xh,xm,xf,kklxmc,kklxdm,kch_id,kch,kcmc,xnm,xnmc,xqm,xqmc(学期中文?),xksj,cxbj,row_id,totalresult` |
| GET | `/cxkccx/cxkccx_cxCxkccxIndex.html?gnmkdm=N255720&layout=default` | — | 重修课程查询页（51 KB） |
| POST | `/cxkccx/cxkccx_cxCxkccxIndex.html?doType=query&gnmkdm=N255720` | **paramMap**：`cxxnm,cxxqm,kkbm_id,kclbdm,bxqsfkk_cx,kkxb_id,kch`（`kch` 来自 `#kcmc_cx`） + jqGrid | 可重修课程列表；`cxkccx_cxYkkjxbxq.html`、`cxkccx_dcList.html` |
| GET | `/jxjhgl/common_cxXxdm.html?_=<ms>&gnmkdm=N255720` | — | 学校代码字符串 `"10566"`；✅ 7 B |

### 4.11 报名与申请（重修 / 缓考补修退选 / 转专业 / 创新学分 / 课程替代 / 辅修报名）

| 方法 | 路径 | 参数 | 响应/说明 |
|---|---|---|---|
| GET | `/cxbm/cxbm_cxXscxbmIndex.html?gnmkdm=N1056&layout=default` | — | 重修报名页（57 KB） |
| POST | `/cxbm/cxbm_cxXscxbmList.html?gnmkdm=N1056` | **实测 body**（`paramMap`）：`doType=&cxxnm=2026&cxxqm=3&pc=1&njdm_id=<年级代码>&zyh_id=<专业代号>&zyfx_id=wfx&kkbm_id=&pyccdm=3&xqh_id=1&kcdmmc=&jsxmgh=&jxbmc=&kklxdm=-1&yxzx=0&kbmbj=-1&tkbsfzy=0&zntxbl=0&zbzqxqjhkcbj=&_search=false&nd=<ms>&queryModel.showCount=15&queryModel.currentPage=1&queryModel.sortName=kch+&queryModel.sortOrder=asc&time=0`（`pc=1` 为第几批报名） | 可报名课程列表（jqGrid）；✅ 222 B（当前无可报） |
| POST | `/cxbm/cxbm_cxXscxbmYbmInfo.html?gnmkdm=N1056` | **实测 body**：`cxxnm=2026&cxxqm=3&pc=1&njdm_id=<年级代码>&zntxbl=0&_search=false&nd=<ms>&queryModel.showCount=100&queryModel.currentPage=1&queryModel.sortName=bmsj+&queryModel.sortOrder=desc&time=0` | 已报名信息（jqGrid）；✅ 225 B |
| GET/POST | `/cxbm/cxbm_cxXscxbmFbmsqList.html`、`cxbm_cxXscxxkList.html`、`cxbm_cxXscxxkFbmsqList.html`、`cxbm_bmXscxbm.html`、`cxbm_bmXscxxk.html`、`cxbm_tbXscxbm.html`、`cxbm_tbXscxxk.html`、`cxbm_cxCtjxbListPage.html`、`cxbm_cxCxbmsqPage.html?xqh_id=`、`cxbm_cxCxxksqPage.html?sskch_id=`、`cxbm_cxCxbmZjxb.html?jxb_id=`、`cxbm_cxZjxbxx.html?jxb_id=`、`cxbm_cxXscxbmInsertzjk.html`、`cxbm_cxJfsjkz.html`、`cxbm_cxXzView.html`、`cxbm_cxSmjfData.html`、`cxbm_cxSmjfView.html`、`cxbm_cxCheckTbXscx.html`、`cxbm_cxTestXscxxk.html`、`cxbm_cxXscxxkYxkInfo.html`、`cxbm_cxXscxbmJfzj.html`、`cxbm_cxXscxxkJfzj.html`、`cxbm_jgcxCxjfjgcxView.html`、`cxbm_tzdCxjftzddy.html`、`cxbm_cxXsKxbzycxkCount.html?doType=query`、`cxbm_cxXsKxcxkCount.html` | — | 重修/补修报名辅助页（教学班、缴费、详情，`xscxbm.js`） |
| GET | `/jxrwbmgl/jxrwxmbm_cxJxrwxmbmIndex.html?gnmkdm=N2511&layout=default` | — | 缓考、补修、退选报名页（50 KB） |
| POST | `/jxrwbmgl/jxrwxmbm_cxJxrwxmbmList.html?pkey=&gnmkdm=N2511` | **实测 body**：仅 jqGrid 通用 | 报名项目列表；✅ 请求抓到（抓包窗口内响应未回） |
| POST/GET | `/jxrwbmgl/jxrwxmbm_cxSingleJxrwxmbmList.html`、`jxrwxmbm_cxJxrwmtxmbmCount.html`、`cxJxxmbmCheckCount.html`、`bmBxiuxxbc.html`、`bmBxxxbc.html`、`bmJxxmZc.html`、`bmMtxxbc.html`、`ckDwjfj.html?xsbmxq_id=`、`ckScfj.html?xsbmxq_id=`、`ckScfj1.html`、`ckScfj2.html`、`cx1056JxrwxmbmList.html`、`cxBkbmksbz.html`、`cxBxiuxxbcyz.html`、`cxBxmtZgmcxx.html`、`cxBxxxbcyz.html`、`cxChecktxzg.html`、`cxCtxsblxx.html`、`cxDyHksqd.html`、`cxHksjPage.html`、`cxJfzt.html`、`cxJxbctxxView.html`、`cxJxxmbmDxkcView.html`、`cxJxxmbmFqhkView.html`、`cxJxxmbmMtyxkcView.html`、`cxJxxmbmMtyxwxView.html`、`cxMtsqzg.html`、`cxQmhkQrxx.html`、`cxSfdyxkms.html`、`cxSfksqyqks.html`、`cxSfybctjxb.html`、`cxSfybm.html`、`cxShtgZg.html`、`cxSqxfsfcg.html`、`cxXgJxrwxmbm.html`、`cxXsxkctxss.html?doType=query`、`cxXzsbjl.html`、`cxYzBmzg.html`、`scJxrwxmbm.html?gnmkdm=N2511`、`scXsbmxqNoSp.html`、`xzScfj.html?xsbmxq_id=`、`zjJxrw1032xmbmIndex.html`、`zjJxrwbxiuxmbmIndex.html`、`zjJxrwbxxmbmIndex.html`、`zjJxrwmtxmbmIndex.html`、`zjJxrwtxxmbmIndex.html`、`zjJxrwxmbm.html`、`zjJxrwxmbmIndex.html`、`xmbmsh_cxXmbmZjxbxx.html` | — | 缓考/补修/退选报名外围（`jxrwxmbm.js` / `xscxbm.js`） |
| GET | `/xszzy/xszzysqgl_cxXszzysqIndex.html?doType=details&gnmkdm=N106204&layout=default` | — | 学生转专业申请页（49 KB） |
| POST | `/xszzy/xszzysqgl_cxXszzysqIndex.html?doType=query&pkey=&gnmkdm=N106204` | **实测 body**：`zrxnm=2026&zrxqm=3&_search=false&nd=<ms>&queryModel.showCount=15&queryModel.currentPage=1&queryModel.sortName=zys+asc%2Cshzt+asc%2Csqsj+&queryModel.sortOrder=desc&time=0` | 转专业申请列表（jqGrid）；✅ 241 B |
| GET/POST | `/xszzy/xszzysqgl_cxTheSameXszzysqNotExist.html`、`sbXszzysqView.html`、`xgXszzysqView.html`、`qxsbXszzysqxx.html`、`tjXszzysqxx.html`、`cxXssfkcxsq.html`、`cxXscxsqyz.html`、`cxsqXszzysqxx.html`、`dcList.html`、`cxYzSfksb.html`、`jsxyzzytjgl_ckJsxyzzytjView.html` | — | 申报/修改/撤销/导出（`xszzysq.js`） |
| GET | `/xmfzgl/xmfzbm_cxXmfzbmIndex.html?gnmkdm=N4755&layout=default` | — | 创新分申请页（50 KB） |
| POST | `/xmfzgl/xmxxwh_cxXmfzxxwhIndex.html?doType=query&gnmkdm=N4755` | **实测 body**：`xmlbmc=创新创业学分&xmflmc=&xmlxmc=&_search=false&nd=<ms>&queryModel.showCount=100&queryModel.currentPage=1&queryModel.sortName=xmflmc%2Cxmlxmc%2Cxmnr%2Cxmdj1%2Cfz+&queryModel.sortOrder=asc&time=0` | 项目库信息（jqGrid）；✅ 90.9 KB（大量项目条目） |
| POST | `/xmfzgl/xmfzbm_cxXmbmqkList.html?pkey=&gnmkdm=N4755` | **实测 body**：`xmlbdm=10&xmlbmc=创新创业学分&_search=false&nd=<ms>&queryModel.showCount=10000&queryModel.currentPage=1&queryModel.sortName=bmsj+&queryModel.sortOrder=asc&time=0` | 已申请项目情况（jqGrid）；✅ 989 B |
| POST | `/xmfzgl/xmfzbm_ckCxcydyqx.html?gnmkdm=N4755` | **实测 body**：`czdm=cxcysqdy` | 是否可申请（权限校验）；✅ 返回 `"1"` |
| GET | `/xmfzgl/commom_cxXmflList.html?xmlbmc=创新创业学分&_=<ms>&gnmkdm=N4755` | `xmlbmc`（URL 编码的中文） | 项目分类列表；✅ 164 B |
| GET | `/xmfzgl/xshdfzcx_cxXshdfzcxIndex.html?gnmkdm=N4780&layout=default` | — | 创新创业获得学分页（43 KB） |
| POST | `/xmfzgl/xshdfzcx_cxXshdfzcxIndex.html?doType=query&gnmkdm=N4780` | **实测 body**：仅 jqGrid 通用 | jqGrid；✅ 336 B。**item 字段**：`xh_id,sjyxfz,zgfzyq,thfzcz,cj,xmlbmc,row_id,totalresult` |
| GET | `/kcthgl/xskcthsq_cxXskcthIndex.html?sqlx=xnkc&gnmkdm=N151530&layout=default` | `sqlx=xnkc`（校内课程替代校内课程）、`xnkcxfjd`（N151535，校内课程替代校内节点）、`xwkcxfjd`（N151550，校外课程替代校内节点） | 课程替代申请页（49 KB ×3，同一页面按 `sqlx` 切换） |
| POST | `/kcthgl/xskcthsq_cxXnkcthsqList.html?doType=query&pkey=&gnmkdm=N151530`、`/kcthgl/xskcthsq_cxXnkcxfjdthsqList.html?doType=query&pkey=&gnmkdm=N151535`、`/kcthgl/xskcthsq_cxXwkcxfjdthsqList.html?doType=query&pkey=&gnmkdm=N151550` | **实测 body**：仅 jqGrid 通用（`queryModel.showCount=99999`） | 三类申请列表（jqGrid）；✅ 均 222 B（空） |
| GET | `/cjxfrdgl/cjxfrdsq_cxCjxfrdsq.html?doType=details&gnmkdm=N306010&layout=default` | — | 校外课程替代校内课程申请页（47 KB） |
| GET/POST | `/kcthgl/xskcthsq_*`、`/cjxfrdgl/cjxfrdsq_*` 其余接口 | — | 见 §5 对应分组 |
| GET | `/fxgl/fxbm_cxXsfxbmIndex.html?gnmkdm=N1053&layout=default` | — | 辅修报名页（47 KB） |
| GET/POST | `fxgl/fxbm_cxFxtblx.html`、`fxbm_cxSameCount.html`、`fxbm_cxSameTypeCount.html`、`fxbm_cxSftbsjn.html`、`fxbm_cxSftgdjks.html`、`fxbm_cxSftyxw.html`、`fxbm_cxTbyyView.html?xsbm_id=`、`fxbm_cxTydl.html`、`fxbm_cxXsfxbmZt.html`、`fxbm_cxXssfbm.html?xh_id=`、`fxbm_cxZjXsfxbmsq.html`、`fxbm_scQxfxtbsq.html?xsbmtb_id=`、`fxbm_scXsfxbm.html?xsbm_id=`、`fxbm_scXsfxtbsq.html?xsbm_id=`、`fxbm_zjXsfxbm.html`、`fxbmkz_cxViewFxbmkz.html` | `fxlbdm=`（辅修类别） | 辅修报名校验/提交/撤销/查看（`xsfxbm.js`） |

### 4.12 其他页面

| 方法 | 路径 | 参数 | 响应/说明 |
|---|---|---|---|
| GET | `/jxxxygl/jxxxfk_cxJxxxfkIndex.html?gnmkdm=N410510&layout=default` | — | 教学信息反馈页（限信息员，50 KB） |
| POST | `/jxxxygl/jxxxfk_cxJxxxfkIndex.html?doType=query&gnmkdm=N410510` | **实测 body**：仅 jqGrid 通用 | jqGrid；✅ `items:[]` |
| GET/POST | `/jxxxygl/jxxxfk_cxClyjlistIndex.html?doType=query`、`jxxxfk_cxIsAllowClick.html`、`jxxxfk_cxJxxxfkIndex2.html?doType=query`、`jxxxfk_cxScfj.html?jxxxyjfk_id=`、`jxxxfk_cxScyjclfj.html?jxxxyjfkclb_id=`、`jxxxfk_cxSfkpj.html?jxxxyjfkclb_id=`、`jxxxfk_dcList.html`、`jxxxfk_fkxxJxxxfkView.html?csrftoken=`、`jxxxfk_pjyjclJxxxPjView.html?jxxxyjfkclb_id=`、`jxxxfk_scJxxxfk.html`、`jxxxfk_scJxxxfk2.html` | — | 反馈提交/撤回/评价（写接口未调用，`cxJxxxfkIndex.js`） |
| GET | `/xtgl/zxwd_cxJwglxtZxwdIndex.html?gnmkdm=N12345&layout=default` | — | 在线问答页（45 KB） |
| POST | `/xtgl/zxwd_cxJwglxtZxwdIndex.html?doType=query&gnmkdm=N12345` | **实测 body**：`questionnr=&userName=&_search=false&nd=<ms>&queryModel.showCount=15&queryModel.currentPage=1&queryModel.sortName=+&queryModel.sortOrder=asc&time=0` | 问答列表；✅ `items:[]` |
| POST | `/xtgl/zxwd_cxXxdl.html?gnmkdm=N12345` | 空 | 问答下拉；✅ 返回 `[]` |
| GET | `/design/viewFunc_cxDesignFuncPageIndex.html?gnmkdm=N219904&layout=default` | — | “按条件查询上课情况”自定义页面（79 KB） |
| POST | `/design/funcData_cxFuncDataList.html?func_widget_guid=<func_widget_guid>` | — | 自定义组件数据（`N219904-cx-min.js`）；导出 `design/funcData_dcFuncDataList.html?func_widget_guid=`；列配置 `POST /xtgl/zdpz_cxZdpzList.html?gnmkdm=N219904` |
| GET | `/xtgl/index_initMenu...` 菜单中 `N219904` 页面依赖的后端列表见 §5 `design/` 分组 | — | — |

### 4.13 wfw 直连（不走 jw 前缀）的接口

| 方法 | 地址 | 参数 | 说明 |
|---|---|---|---|
| POST | `https://wfw.gdou.edu.cn/kkqkcx/kkqkcx_cxKcxsxxGJH.html?gnmkdm=N153540` | 空 body | 1651 B 数组；✅ |
| POST | `https://wfw.gdou.edu.cn/xssygl/sykbcx_cxSykbcxxsIndex.html?doType=query&gnmkdm=N2151` | `xnm&xqm&kzlx=ck&xsdm=&kclbdm=&kclxdm=` + jqGrid 通用 | `items:[]`；✅ |
| POST | `https://wfw.gdou.edu.cn/jssygl/sykbcx_cxKfxSykbcxIndex.html?doType=query&gnmkdm=N704551` | 同上 | `"没有访问权限!"`；✅ |

> 这三条在前端脚本里直接写成 `wfw.gdou.edu.cn/...`，不带 `/https://jw.gdou.edu.cn` 前缀，实测 WebVPN 允许（但无权限接口返回纯文本）。

---

### 4.14 共享组件与首页看板（来自框架脚本，静态发现，未逐个实测）

这些接口定义在公共框架脚本里（不在任何单个菜单页的 JS 中），由所有页面共享或由首页看板调用：

| 来源脚本 | 接口 | 说明 |
|---|---|---|
| `jquery.zftal.contact-min.js` | `xtgl/comm_cxZydmList.html`、`xtgl/comm_cxZyfxList.html`、`xtgl/comm_cxBjdmList.html`、`xtgl/comm_cxXxdmList.html`、`xtgl/list_cxDataList.html`、`grid/grid_cxCommonSelect.html`、`jcgl/common_cxCommonJcSelect.html`、`xkgl/common_cxPluginMsg.html`、`xtgl/init_changeLocal.html`、`combbdy/combbdy_cxBbgsxx.html`、`query/query_cxSpYwdmExist.html`、`query/query_cxSpYwdmExist2.html`、`sp/spSetting_cxSelectBusiness.html`、`sp/spSetting_cxLcgz.html`、`design/viewReport_cxFineReportViewIndex.html`、`report/report_cxFineReportViewIndex.html` | 通用下拉/列表/表格选择/节次选择/插件提示/切换语言/报表入口 |
| `index_v5.js` | `xtgl/index_cxFuncIndex.html`、`xtgl/index_cxYhxxIndex.html`、`xtgl/index_cxBczjsygnmk.html`、`xtgl/index_cxNews.html`、`xtgl/dl_logout.html`、`xtgl/mmgl_xgMm.html`、`xtgl/index_xgDlMm.html`、`xtgl/index_xgGrxxIndex.html`、`xtgl/index_xgPageNumIndex.html`、`xtgl/init_cxGnPage.html`、`xtgl/index_initMenu.html` | 框架主菜单/用户信息/功能索引/注销/修改密码/个人资料 |
| `jwglxt_index.js` | `xtgl/index_cxXsGxkxfwxm.html`、`xtgl/index_cxXsxjydxxtx.html`、`xtgl/index_cxJssfqy.html`、`xtgl/index_cxSzmrjs.html`、`xtgl/index_cxAreaOne.html` ~ `index_cxAreaSix.html`、`xtgl/index_cxZjsy.html`、`xtgl/index_cxWdyy.html`、`xtgl/index_cxGlwdyyView.html`、`xtgl/index_yhqhAccount.html`、`xtgl/index_yhgrzhqhAccount.html`、`xtgl/index_cxGnjsView.html`、`xtgl/index_cxXxdlztgx.html`、`xtgl/index_cxXttsxx.html`、`xtgl/index_cxBsxtsj.html`、`xtgl/index_cxKkyjxx.html`、`xtgl/index_cxKkyjxxUpdate.html`、`xtgl/index_cxXfqrsj.html`、`xtgl/index_cxLyyjxx.html`、`xtgl/index_cxXsxyyjtx.html`、`xtgl/index_cxXsxyyjtxView.html`、`xtgl/index_cxJsjkxxList.html`、`xtgl/index_cxJsjkxxView.html`、`xtgl/index_cxXspjWtjNum.html`、`xtgl/index_cxFxjftsNum.html`、`xtgl/index_cxUpdateFxjftszt.html`、`xtgl/index_cxThpjWtjNum.html`、`xtgl/index_cxDdpjWtjNum.html`、`xtgl/index_cxLdpjWtjNum.html`、`xtgl/index_cxKsjkxxList.html`、`xtgl/index_cxKczywIndex.html`、`xtgl/index_cxXjyjtxIndex.html`、`xtgl/index_cxXjyjqrzt.html`、`xtgl/index_cxXyjdIndex.html`、`xtgl/index_cxXyjdqrzt.html` 等 | 首页看板数据（消息数、预警提醒、学期日历区六块 Area、考试/评教提醒、账户等）与各业务模块入口（含 `xspjgl/`、`jxbpjgl/`、`jcap/`、`jcjsgl/`、`jcydgl/`、`jczdgl/`、`qnjspxgl/`、`xyyjgl/` 等端入口页面） |
| `index.js` | `zdytj/zdytj_cxYhcxtjpzList.html`、`zdytj/zdytj_cxYhcxtjpzView.html`、`zdytj/zdytj_bcYhcxtjpzjmx.html` | 用户画像/统计条配置 |
| `JxzxjhCommonUtils.js` | `jxzxjhgl/jxzxjhxxwh_cxXsyxxfwhIndex.html`、`jxjhgl/common_cxLoadedDialogPageLocal.html`、`sp/spSetting_cxToShPage.html`、`sp/spSetting_cxPlshPage.html`、`pyfagl/pyfaxfyq_cxKczIndex.html`、`xsxxxggl/xsxxwh_cxSsxList.html`、`query/query_cxToEditFck.html` | 教学计划公共组件（审核/送审/培养方案课程组） |

> 以上均已收入 §5 附录对应分组（`xtgl`、`sp`、`report`、`design`、`grid`、`jcgl`、`zdytj`、`jxjhgl`、`pyfagl`、`jcydgl` 等），合计使全量清单从 625 条增至 625 条。

## 5. 全量接口清单（按模块，共 625 条）

> 说明：本清单由「页面专属 JS + 各菜单页 DOM + 实测抓包」静态扫描汇总，**共 625 条**。`实测` 列表示本次真实抓到过该路径的 XHR/表单请求及最大响应体大小；`✅` 表示已实测；空 `—` 表示仅静态引用（多数是弹窗/导出/写接口，或当前学期无数据未触发）。🚫 表示实测返回无权限/错误：见 §7。

### 5.1 模块分布

| 模块 | 业务含义 | 接口数 | 已实测 |
|---|---|---|---|
| xtgl | 系统管理 | 97 | 7 |
| jxrwbmgl | 教学任务报名 | 51 | 1 |
| xsxxxggl | 学生信息管理 | 35 | 1 |
| kbdy | 课表打印 | 31 | 1 |
| cxbm | 重修报名 | 29 | 2 |
| cjcx | 成绩查询 | 26 | 1 |
| kcthgl | 课程替代 | 25 | 3 |
| xmfzgl | 项目分值(创新学分) | 22 | 5 |
| xsxk | 学生选课 | 20 | 1 |
| xkgl | 选课管理 | 18 | 0 |
| xszzy | 学生转专业 | 18 | 1 |
| fxgl | 辅修报名 | 17 | 0 |
| kbcx | 课表查询 | 17 | 2 |
| bysxxcx | 毕业/成绩表打印 | 15 | 1 |
| jsjxrl | 教学日历 | 15 | 1 |
| cdjy | 场地借用(空教室) | 14 | 1 |
| xsxy | 学生学业 | 14 | 2 |
| jxxxygl | 教学信息反馈 | 12 | 1 |
| kwgl | 考试管理 | 12 | 1 |
| cjpmtj | 成绩排名统计 | 10 | 0 |
| jxzxjhgl | 教学执行计划 | 10 | 1 |
| kcyx | 课程预选 | 9 | 0 |
| xjyd | 学籍异动 | 9 | 0 |
| xkcx | 选课查询 | 8 | 1 |
| paycenter | 支付中心 | 7 | 0 |
| query | 通用查询 | 7 | 1 |
| kbdy2 | 辅修二学位课表 | 5 | 0 |
| design | 自定义查询 | 4 | 0 |
| sp |  | 4 | 0 |
| xyyjgl | 学业预警管理 | 4 | 0 |
| cxkccx | 重修课程查询 | 3 | 0 |
| jxbpjgl |  | 3 | 0 |
| jxjhgl | 教学计划公共 | 3 | 1 |
| kckgl | 课程大纲 | 3 | 0 |
| zdytj | 专业分流统计 | 3 | 0 |
| bygl | 毕业审核 | 2 | 1 |
| cjtjfx | 成绩统计分析 | 2 | 0 |
| combbdy | 通用表单查看 | 2 | 0 |
| jssygl | 培养方案课表(师) | 2 | 1 |
| kwxxcx | 考务信息查询 | 2 | 0 |
| lcgl | 流程管理 | 2 | 0 |
| mxdx | 免修/学分认定 | 2 | 0 |
| pkglcommon | 排课公共 | 2 | 0 |
| pyfagl | 培养方案 | 2 | 0 |
| xjyj | 学籍预警 | 2 | 1 |
| xsjcgl | 学生奖惩 | 2 | 0 |
| xssygl | 培养方案课表(生) | 2 | 1 |
| xyyjjk | 学业预警监看 | 2 | 0 |
| cjxfrdgl | 成绩学分认定 | 1 | 0 |
| commonShow | 公共组件 | 1 | 0 |
| grid |  | 1 | 0 |
| jcgl |  | 1 | 0 |
| jcjsgl |  | 1 | 0 |
| jcydgl |  | 1 | 0 |
| jczdgl |  | 1 | 0 |
| jkap |  | 1 | 0 |
| jxdmgl | 考勤管理 | 1 | 0 |
| jzgl |  | 1 | 0 |
| kkqkcx | 开课学时查询 | 1 | 1 |
| ksglcommon |  | 1 | 0 |
| licenses | 授权 | 1 | 0 |
| pkglmd | 排课名单 | 1 | 0 |
| qnjspxgl |  | 1 | 0 |
| report |  | 1 | 0 |
| xjgl | 学籍管理 | 1 | 0 |
| xkgzsz | 选课规则设置 | 1 | 0 |
| xspjgl |  | 1 | 0 |

### 5.2 接口明细

### xtgl（系统管理，97 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `xtgl/comm_cxBjdmList.html` |  | `jquery.zftal.contact-min.js` | ✅ GET · 2.8 KB |
| `xtgl/comm_cxBjdmPaged.html` | `?localeKey=` | `zzxkYzb.js` | — |
| `xtgl/comm_cxJcsjList.html` | `?lxdm=0036` | `zzxkYzb.js` | — |
| `xtgl/comm_cxKkbmPaged.html` | `?localeKey=` | `zzxkYzb.js` | — |
| `xtgl/comm_cxNjPaged.html` |  | `zzxkYzb.js` | — |
| `xtgl/comm_cxXxdmList.html` |  | `jquery.zftal.contact-min.js` | — |
| `xtgl/comm_cxXydmPaged.html` | `?localeKey=` | `zzxkYzb.js` | — |
| `xtgl/comm_cxZydmList.html` |  | `jquery.zftal.contact-min.js` | ✅ GET · 3.9 KB |
| `xtgl/comm_cxZydmPaged.html` | `?localeKey=` | `zzxkYzb.js` | — |
| `xtgl/comm_cxZyfxList.html` |  | `jquery.zftal.contact-min.js` | ✅ GET · 1.1 KB |
| `xtgl/dl_logout.html` | `?t=` | `index_v5.js`、`jwglxt_index.js` | — |
| `xtgl/file_cxDownFilemd.html` |  | `cxXsksxxIndex.js` | — |
| `xtgl/file_cxPlDownFile.html` | `?ids=` | `jsjxrlck.js` | — |
| `xtgl/index_changeRole.html` |  | 页:jxzxjhck_cxJxzxjhckIndex.html、页:xjyj_cxXjyjIndex.html、页:bysh_cxByshjgHcIndex.html | — |
| `xtgl/index_cxAreaFive.html` | `?localeKey=` | `jwglxt_index.js` | — |
| `xtgl/index_cxAreaFour.html` | `?localeKey=` | `jwglxt_index.js` | — |
| `xtgl/index_cxAreaOne.html` | `?localeKey=` | `jwglxt_index.js` | — |
| `xtgl/index_cxAreaSix.html` | `?localeKey=` | `jwglxt_index.js` | — |
| `xtgl/index_cxAreaThree.html` | `?localeKey=` | `jwglxt_index.js` | — |
| `xtgl/index_cxAreaTwo.html` | `?localeKey=` | `jwglxt_index.js` | — |
| `xtgl/index_cxBczjsygnmk.html` |  | `index_v5.js` | — |
| `xtgl/index_cxBsxtsj.html` |  | `jwglxt_index.js` | — |
| `xtgl/index_cxDddz.html` | `?type=wljx&cdwz=0` | 菜单页 | — |
| `xtgl/index_cxDdpjWtjNum.html` |  | `jwglxt_index.js` | — |
| `xtgl/index_cxFuncIndex.html` | `?u=` | `index_v5.js` | — |
| `xtgl/index_cxFxjftsNum.html` |  | `jwglxt_index.js` | — |
| `xtgl/index_cxGlwdyyView.html` |  | `jwglxt_index.js` | — |
| `xtgl/index_cxGnjsView.html` |  | `jwglxt_index.js` | — |
| `xtgl/index_cxGxDlztxx.html` | `?dlztxxtj_id=` | 菜单页 | — |
| `xtgl/index_cxJsJhkcjcsqWtjNum.html` |  | `jwglxt_index.js` | — |
| `xtgl/index_cxJsjkxxList.html` |  | `jwglxt_index.js` | — |
| `xtgl/index_cxJsjkxxView.html` |  | `jwglxt_index.js` | — |
| `xtgl/index_cxJssfqy.html` |  | `jwglxt_index.js` | — |
| `xtgl/index_cxKczywIndex.html` |  | `jwglxt_index.js` | — |
| `xtgl/index_cxKkyjxx.html` |  | `jwglxt_index.js` | — |
| `xtgl/index_cxKkyjxxUpdate.html` |  | `jwglxt_index.js` | — |
| `xtgl/index_cxKsjkxxList.html` |  | `jwglxt_index.js` | — |
| `xtgl/index_cxLdpjWtjNum.html` |  | `jwglxt_index.js` | — |
| `xtgl/index_cxLyyjxx.html` |  | `jwglxt_index.js` | — |
| `xtgl/index_cxMenuList.html` |  | 菜单页 | — |
| `xtgl/index_cxNews.html` | `?localeKey=` | `index_v5.js` | — |
| `xtgl/index_cxSzmrjs.html` | `?localeKey=` | `jwglxt_index.js` | — |
| `xtgl/index_cxThpjWtjNum.html` |  | `jwglxt_index.js` | — |
| `xtgl/index_cxTodoListView.html` |  | 菜单页 | — |
| `xtgl/index_cxUpdateFxjftszt.html` |  | `jwglxt_index.js` | — |
| `xtgl/index_cxWdyy.html` | `?localeKey=` | `jwglxt_index.js` | ✅ POST · 2 B |
| `xtgl/index_cxXfqrsj.html` |  | `jwglxt_index.js` | — |
| `xtgl/index_cxXjyjqrzt.html` |  | `jwglxt_index.js` | — |
| `xtgl/index_cxXjyjtxIndex.html` |  | `jwglxt_index.js` | — |
| `xtgl/index_cxXsGxkxfwxm.html` |  | `jwglxt_index.js` | — |
| `xtgl/index_cxXspjWtjNum.html` |  | `jwglxt_index.js` | — |
| `xtgl/index_cxXsxjydxxtx.html` |  | `jwglxt_index.js` | — |
| `xtgl/index_cxXsxyyjtx.html` |  | `jwglxt_index.js` | — |
| `xtgl/index_cxXsxyyjtxView.html` | `?key=` | `jwglxt_index.js` | — |
| `xtgl/index_cxXttsxx.html` |  | `jwglxt_index.js` | — |
| `xtgl/index_cxXxdlztgx.html` |  | `jwglxt_index.js` | — |
| `xtgl/index_cxXyjdIndex.html` |  | `jwglxt_index.js` | — |
| `xtgl/index_cxXyjdqrzt.html` |  | `jwglxt_index.js` | — |
| `xtgl/index_cxYhxxIndex.html` | `?xt=jw&localeKey=` | `index_v5.js` | ✅ GET · 3.1 KB |
| `xtgl/index_cxZjsy.html` | `?localeKey=` | `jwglxt_index.js` | — |
| `xtgl/index_initMenu.html` | `?jsdm= ?pageStyle=` | `index_v5.js`、`jwglxt_index.js`、菜单页 | — |
| `xtgl/index_scCjxgtctx.html` |  | 菜单页 | — |
| `xtgl/index_setDiskLicence.html` | `?diskLicence=` | 菜单页 | — |
| `xtgl/index_xgDlMm.html` |  | `index_v5.js` | — |
| `xtgl/index_xgGrxxIndex.html` |  | `index_v5.js` | — |
| `xtgl/index_xgPageNumIndex.html` |  | `index_v5.js` | — |
| `xtgl/index_yhgrzhqhAccount.html` |  | `jwglxt_index.js` | — |
| `xtgl/index_yhqhAccount.html` |  | `jwglxt_index.js` | — |
| `xtgl/init_changeLocal.html` |  | `jquery.zftal.contact-min.js` | — |
| `xtgl/init_cxBrowser.html` |  | 菜单页、页:jxzxjhck_cxJxzxjhckIndex.html、页:xjyj_cxXjyjIndex.html | — |
| `xtgl/init_cxGnPage.html` |  | `index_v5.js` | — |
| `xtgl/list_cxDataList.html` |  | `jquery.zftal.contact-min.js` | — |
| `xtgl/login_loginIndex.html` |  | 页:xsxyqk_cxXsxyqkIndex.html | — |
| `xtgl/login_slogin.html` | `?language=` | `jquery.zftal.contact-min.js` | — |
| `xtgl/mmgl_xgMm.html` |  | `index_v5.js` | — |
| `xtgl/progress_cxProgressStatus.html` | `?key=score_print_processed ?key=cjcx_score_processed ?key=jfzm_print_processed_key` | `cxXscjzbdyIndexXs.js`、`cxXscjzbdyFunc.js`、`cxDgXscj.js` | — |
| `xtgl/rzgl_cxAddRdrz.html` |  | 页:cjxfrdsq_cxCjxfrdsq.html | — |
| `xtgl/wjyl_cxWjyl.html` |  | `jsjxrlck.js`、`cxXsksxxIndex.js` | — |
| `xtgl/xtsz_cxXtsz.html` | `?ssmk=JHMK&gnmkdm=N1501&layout=default` | 菜单页 | — |
| `xtgl/zxwd_cxBchfZxwd.html` |  | `cxJwglxtZxwdIndex.js` | — |
| `xtgl/zxwd_cxClearXxdl.html` |  | `cxJwglxtZxwdIndex.js` | — |
| `xtgl/zxwd_cxGz.html` |  | `cxJwglxtZxwdIndex.js` | — |
| `xtgl/zxwd_cxHfzxwdIndex.html` | `?questionId=` | `cxJwglxtZxwdIndex.js` | — |
| `xtgl/zxwd_cxjjZxwd.html` |  | `cxJwglxtZxwdIndex.js` | — |
| `xtgl/zxwd_cxJsjbxx.html` |  | `cxJwglxtZxwdIndex.js` | — |
| `xtgl/zxwd_cxJwglxtZxwdIndex.html` | `?doType=query` | `cxJwglxtZxwdIndex.js`、菜单页、页:zxwd_cxJwglxtZxwdIndex.html | ✅ POST · 219 B |
| `xtgl/zxwd_cxQxgz.html` |  | `cxJwglxtZxwdIndex.js` | — |
| `xtgl/zxwd_cxXxdl.html` |  | `cxJwglxtZxwdIndex.js` | ✅ POST · 2 B |
| `xtgl/zxwd_cxZjdxZxwd.html` | `?questionId=` | `cxJwglxtZxwdIndex.js` | — |
| `xtgl/zxwd_hfBcZjdxZxwd.html` |  | `cxJwglxtZxwdIndex.js` | — |
| `xtgl/zxwd_hfZjdxZxwd.html` |  | `cxJwglxtZxwdIndex.js` | — |
| `xtgl/zxwd_scZxwd.html` |  | `cxJwglxtZxwdIndex.js` | — |
| `xtgl/zxwd_xgBcZxwd.html` |  | `cxJwglxtZxwdIndex.js` | — |
| `xtgl/zxwd_xgZjdxZxwd.html` |  | `cxJwglxtZxwdIndex.js` | — |
| `xtgl/zxwd_zjBcZxwd.html` |  | `cxJwglxtZxwdIndex.js` | — |
| `xtgl/zxwd_zjZjdxZxwd.html` |  | `cxJwglxtZxwdIndex.js` | — |
| `xtgl/zxwd_zjZxwd.html` |  | `cxJwglxtZxwdIndex.js` | — |

### jxrwbmgl（教学任务报名，51 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `jxrwbmgl/jxrwxmbm_bmBxiuxxbc.html` |  | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_bmBxxxbc.html` |  | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_bmJxxmZc.html` |  | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_bmMtxxbc.html` |  | `jxrwxmbm.js`、`xscxbm.js` | — |
| `jxrwbmgl/jxrwxmbm_ckDwjfj.html` | `?xsbmxq_id=` | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_ckScfj.html` | `?xsbmxq_id=` | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_ckScfj1.html` | `?xsbmxq_id=` | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_ckScfj2.html` | `?xsbmxq_id=` | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_cx1056JxrwxmbmList.html` |  | `xscxbm.js` | — |
| `jxrwbmgl/jxrwxmbm_cxBkbmksbz.html` |  | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_cxBxiuxxbcyz.html` |  | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_cxBxmtZgmcxx.html` |  | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_cxBxxxbcyz.html` |  | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_cxChecktxzg.html` |  | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_cxCtxsblxx.html` |  | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_cxDyHksqd.html` |  | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_cxHksjPage.html` |  | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_cxJfzt.html` |  | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_cxJxbctxxView.html` |  | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_cxJxrwmtxmbmCount.html` |  | `xscxbm.js` | — |
| `jxrwbmgl/jxrwxmbm_cxJxrwxmbmIndex.html` | `?gnmkdm=N2511&layout=default` | `xscxbm.js`、菜单页、页:jxrwxmbm_cxJxrwxmbmIndex.html | — |
| `jxrwbmgl/jxrwxmbm_cxJxrwxmbmList.html` | `?pkey=` | `jxrwxmbm.js` | ✅ POST · 无响应体 |
| `jxrwbmgl/jxrwxmbm_cxJxxmbmCheckCount.html` |  | `xscxbm.js` | — |
| `jxrwbmgl/jxrwxmbm_cxMtsqzg.html` |  | `jxrwxmbm.js`、`xscxbm.js` | — |
| `jxrwbmgl/jxrwxmbm_cxQmhkQrxx.html` |  | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_cxSfdyxkms.html` |  | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_cxSfksqyqks.html` |  | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_cxSfybctjxb.html` |  | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_cxSfybm.html` |  | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_cxShtgZg.html` |  | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_cxSingleJxrwxmbmList.html` |  | `xscxbm.js` | — |
| `jxrwbmgl/jxrwxmbm_cxSqxfsfcg.html` |  | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_cxXgJxrwxmbm.html` |  | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_cxXsxkctxss.html` | `?doType=query` | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_cxXzsbjl.html` |  | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_cxYzBmzg.html` |  | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_scJxrwxmbm.html` | `?gnmkdm=N2511` | `jxrwxmbm.js`、`xscxbm.js` | — |
| `jxrwbmgl/jxrwxmbm_scXsbmxqNoSp.html` |  | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_xzScfj.html` | `?xsbmxq_id=` | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_zjJxrw1032xmbmIndex.html` |  | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_zjJxrwbxiuxmbmIndex.html` |  | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_zjJxrwbxxmbmIndex.html` |  | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_zjJxrwmtxmbmIndex.html` |  | `jxrwxmbm.js`、`xscxbm.js` | — |
| `jxrwbmgl/jxrwxmbm_zjJxrwtxxmbmIndex.html` |  | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_zjJxrwxmbm.html` |  | `xscxbm.js` | — |
| `jxrwbmgl/jxrwxmbm_zjJxrwxmbmIndex.html` |  | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_zjJxxmbmDxkcView.html` |  | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_zjJxxmbmFqhkView.html` |  | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_zjJxxmbmMtyxkcView.html` |  | `jxrwxmbm.js` | — |
| `jxrwbmgl/jxrwxmbm_zjJxxmbmMtyxwxView.html` |  | `jxrwxmbm.js` | — |
| `jxrwbmgl/xmbmsh_cxXmbmZjxbxx.html` |  | `jxrwxmbm.js` | — |

### xsxxxggl（学生信息管理，35 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `xsxxxggl/xsgrxxwh_cxSameXsxxsqCount.html` |  | `cxXsGrxxxgIndex.js` | — |
| `xsxxxggl/xsgrxxwh_cxShxxCount.html` |  | `cxXsGrxxxgIndex.js` | — |
| `xsxxxggl/xsgrxxwh_cxTjXsgrxx.html` |  | `cxXsGrxxxgIndex.js` | — |
| `xsxxxggl/xsgrxxwh_cxXsbyxxqr.html` | `?xh_id=` | `cxXsGrxxxgIndex.js` | — |
| `xsxxxggl/xsgrxxwh_cxXsgrxx.html` | `?gnmkdm=N100801&layout=default&ckfa=1` | 菜单页、页:xsgrxxwh_cxXsgrxx.html、页:xsxyqk_cxXsxyqkIndex.html | — |
| `xsxxxggl/xsgrxxwh_cxXsgrxxNum.html` |  | `cxXsGrxxxgIndex.js` | — |
| `xsxxxggl/xsgrxxwh_cxXsGrxxxgIndex.html` |  | 菜单页、页:xsgrxxwh_cxXsGrxxxgIndex.html | — |
| `xsxxxggl/xsgrxxwh_cxXsPyfaxxwhIndex.html` | `?fromXh_id=${fromXh_id}` | `ckXsxx.js` | — |
| `xsxxxggl/xsgrxxwh_scXsxxXgsq.html` | `?xsxxxgsq_id=` | `cxXsGrxxxgIndex.js` | — |
| `xsxxxggl/xsgrxxwh_xgBcXsgrxx.html` | `?sqzt=0` | `cxXsGrxxxgIndex.js` | — |
| `xsxxxggl/xsgrxxwh_xgBcXsgrxxTwo.html` | `?sqzt=0` | `cxXsGrxxxgIndex.js` | — |
| `xsxxxggl/xsgrxxwh_xgXsgrxx.html` |  | `cxXsGrxxxgIndex.js` | — |
| `xsxxxggl/xsxxsh_cxXsxghxx.html` | `?ids=` | `cxXsGrxxxgIndex.js` | — |
| `xsxxxggl/xsxxsh_cxXsxgqxx.html` | `?ids=` | `cxXsGrxxxgIndex.js` | — |
| `xsxxxggl/xsxxwh_cxBcQrbyzp.html` |  | `ckXsxx.js` | — |
| `xsxxxggl/xsxxwh_cxBjxxList.html` |  | `ckXsxx.js` | — |
| `xsxxxggl/xsxxwh_cxCkDgxsxx.html` |  | `ckXsxx.js` | — |
| `xsxxxggl/xsxxwh_cxCkScfj.html` | `?xsxxxgsq_id=` | `cxXsGrxxxgIndex.js` | — |
| `xsxxxggl/xsxxwh_cxDjksxx.html` | `?xh_id=${xh_id}&fromXh_id=${fromXh_id}` | `ckXsxx.js` | — |
| `xsxxxggl/xsxxwh_cxFxzyxx.html` | `?xh_id=${xh_id}&fromXh_id=${fromXh_id}` | `ckXsxx.js` | — |
| `xsxxxggl/xsxxwh_cxSqxxList.html` |  | `cxLnCjpmtjIndex.js` | — |
| `xsxxxggl/xsxxwh_cxSsxList.html` |  | `JxzxjhCommonUtils.js` | — |
| `xsxxxggl/xsxxwh_cxViewKbzg.html` |  | `ckXsxx.js` | — |
| `xsxxxggl/xsxxwh_cxWzyxx.html` | `?xh_id=${xh_id}&fromXh_id=${fromXh_id}` | `ckXsxx.js` | — |
| `xsxxxggl/xsxxwh_cxXqm.html` |  | `ckXsxx.js` | — |
| `xsxxxggl/xsxxwh_cxXsjtcy.html` | `?xh_id=${$(` | `ckXsxx.js` | — |
| `xsxxxggl/xsxxwh_cxXsxgsqList.html` | `?pkey=` | `cxXsGrxxxgIndex.js` | ✅ POST · 219 B |
| `xsxxxggl/xsxxwh_cxXsxkxx.html` | `?fromXh_id=${fromXh_id}` | `ckXsxx.js` | — |
| `xsxxxggl/xsxxwh_cxXsxnjd.html` | `?xh_id=${xh_id}&fromXh_id=${fromXh_id}` | `ckXsxx.js` | — |
| `xsxxxggl/xsxxwh_cxXsxxjl.html` | `?xh_id=${xh_id}&fromXh_id=${fromXh_id}` | `ckXsxx.js` | — |
| `xsxxxggl/xsxxwh_cxXsxxxgzd.html` |  | `cxXsGrxxxgIndex.js` | — |
| `xsxxxggl/xsxxwh_cxXxqm.html` |  | `ckXsxx.js` | — |
| `xsxxxggl/xsxxwh_cxXzScfj.html` | `?xsxxxgsq_id=` | `cxXsGrxxxgIndex.js` | — |
| `xsxxxggl/xsxxwh_cxZxzyxx.html` | `?xh_id=${xh_id}&fromXh_id=${fromXh_id}` | `ckXsxx.js` | — |
| `xsxxxggl/xsxxwh_cxZyfxPaged.html` | `?localeKey=` | `zzxkYzb.js` | — |

### kbdy（课表打印，31 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `kbdy/bjkbdy_cxBjkbdyIndex.html` |  | 菜单页、页:bjkbdy_cxBjkbdyIndex.html | — |
| `kbdy/bjkbdy_cxBjkbdyTjkbList.html` |  | `bjkbdy.js` | — |
| `kbdy/bjkbdy_cxDcExcelBjkb.html` | `?exceltopdf=1` | `bjkbdy.js` | — |
| `kbdy/bjkbdy_cxDcExcelBjkb13754.html` |  | `bjkbdy.js` | — |
| `kbdy/bjkbdy_cxDcExcelBjkblb.html` |  | `bjkbdy.js` | — |
| `kbdy/bjkbdy_cxDcExceldkb.html` |  | `bjkbdy.js` | — |
| `kbdy/bjkbdy_cxDcExcelQxkb10966.html` |  | `bjkbdy.js` | — |
| `kbdy/bjkbdy_cxDcExcelSlhlBjkb.html` |  | `bjkbdy.js` | — |
| `kbdy/bjkbdy_cxDcExcelxqkb.html` |  | `bjkbdy.js` | — |
| `kbdy/bjkbdy_cxDcExcelxqkb10654.html` |  | `bjkbdy.js` | — |
| `kbdy/bjkbdy_cxDcExcelZckb.html` |  | `bjkbdy.js` | — |
| `kbdy/bjkbdy_cxDcExcelzxBjkb.html` |  | `bjkbdy.js` | — |
| `kbdy/bjkbdy_cxDcQxBjkb.html` |  | `xskbcx.js` | — |
| `kbdy/bjkbdy_cxDcQxkb.html` |  | `bjkbdy.js` | — |
| `kbdy/bjkbdy_cxDcZjjczykb.html` |  | `bjkbdy.js` | — |
| `kbdy/bjkbdy_cxDcZjjczykbpdf.html` |  | `bjkbdy.js` | — |
| `kbdy/bjkbdy_cxKbzdxsxx.html` |  | `fxzykbdy.js`、`bjkbdy.js`、`xskbcx.js` | ✅ POST · 917 B |
| `kbdy/bjkbdy_cxPldcBjkb.html` |  | `bjkbdy.js` | — |
| `kbdy/bjkbdy_cxScdkb.html` |  | `bjkbdy.js` | — |
| `kbdy/bjkbdy_cxXnxqsfkz.html` |  | `fxzykbdy.js`、`bjkbdy.js`、`xskbcx.js` | — |
| `kbdy/bjkbdy_cxZcxx.html` |  | `bjkbdy.js` | — |
| `kbdy/bjkbdy_plscgzpdfBjkb.html` | `?doType=table` | `bjkbdy.js` | — |
| `kbdy/bjkbdy_shcpdfBjkb.html` | `?doType=list` | `bjkbdy.js` | — |
| `kbdy/bjkbdy_shcpdfFkdyBjkb.html` | `?doType=table` | `bjkbdy.js` | — |
| `kbdy/bjkbdy_ylBjkbdyIndex.html` |  | `bjkbdy.js` | — |
| `kbdy/bjkbdy2_cxDcQxBjkb.html` |  | `bjkbdy.js` | — |
| `kbdy/jskbdy_cxTimeModelList.html` |  | `xskbcx.js` | — |
| `kbdy/jskbdy_cxXsdjList2.html` |  | `xskbcx.js` | — |
| `kbdy/xskbdy_cxJxbtkjlView.html` |  | `xskbcx.js` | — |
| `kbdy/xskbdy_cxSjkcxx.html` | `?doType=query` | `xskbcx.js` | — |
| `kbdy/xskbdy_cxSxkcxx.html` | `?doType=query` | `xskbcx.js` | — |

### cxbm（重修报名，29 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `cxbm/cxbm_bmXscxbm.html` |  | `xscxbm.js` | — |
| `cxbm/cxbm_bmXscxxk.html` |  | `xscxbm.js` | — |
| `cxbm/cxbm_cxCheckTbXscx.html` |  | `xscxbm.js` | — |
| `cxbm/cxbm_cxCtjxbListPage.html` |  | `xscxbm.js` | — |
| `cxbm/cxbm_cxCxbmsqPage.html` | `?xqh_id=` | `xscxbm.js` | — |
| `cxbm/cxbm_cxCxbmZjxb.html` | `?jxb_id=` | `xscxbm.js` | — |
| `cxbm/cxbm_cxCxxksqPage.html` | `?sskch_id=` | `xscxbm.js` | — |
| `cxbm/cxbm_cxJfsjkz.html` |  | `xscxbm.js` | — |
| `cxbm/cxbm_cxSmjfData.html` |  | `xscxbm.js` | — |
| `cxbm/cxbm_cxSmjfView.html` |  | `xscxbm.js` | — |
| `cxbm/cxbm_cxTestXscxxk.html` |  | `xscxbm.js` | — |
| `cxbm/cxbm_cxXscxbmFbmsqList.html` |  | `xscxbm.js` | — |
| `cxbm/cxbm_cxXscxbmIndex.html` |  | 菜单页、页:cxbm_cxXscxbmIndex.html | — |
| `cxbm/cxbm_cxXscxbmInsertzjk.html` |  | `xscxbm.js` | — |
| `cxbm/cxbm_cxXscxbmJfzj.html` |  | `xscxbm.js` | — |
| `cxbm/cxbm_cxXscxbmList.html` |  | `xscxbm.js` | ✅ POST · 222 B |
| `cxbm/cxbm_cxXscxbmYbmInfo.html` |  | `xscxbm.js` | ✅ POST · 225 B |
| `cxbm/cxbm_cxXscxxkFbmsqList.html` |  | `xscxbm.js` | — |
| `cxbm/cxbm_cxXscxxkJfzj.html` |  | `xscxbm.js` | — |
| `cxbm/cxbm_cxXscxxkList.html` |  | `xscxbm.js` | — |
| `cxbm/cxbm_cxXscxxkYxkInfo.html` |  | `xscxbm.js` | — |
| `cxbm/cxbm_cxXsKxbzycxkCount.html` | `?doType=query` | `jxrwxmbm.js`、`xscxbm.js` | — |
| `cxbm/cxbm_cxXsKxcxkCount.html` |  | `xscxbm.js` | — |
| `cxbm/cxbm_cxXzView.html` |  | `xscxbm.js` | — |
| `cxbm/cxbm_cxZjxbxx.html` | `?jxb_id=` | `xscxbm.js` | — |
| `cxbm/cxbm_jgcxCxjfjgcxView.html` |  | `xscxbm.js` | — |
| `cxbm/cxbm_tbXscxbm.html` |  | `xscxbm.js` | — |
| `cxbm/cxbm_tbXscxxk.html` |  | `xscxbm.js` | — |
| `cxbm/cxbm_tzdCxjftzddy.html` |  | `xscxbm.js` | — |

### cjcx（成绩查询，26 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `cjcx/cjcx_bjdyBjcjWord.html` |  | `cxDgXscj.js` | — |
| `cjcx/cjcx_cjqr.html` |  | `cxDgXscj.js` | — |
| `cjcx/cjcx_cxBcxscjmxdx.html` |  | `cxDgXscj.js` | — |
| `cjcx/cjcx_cxCjjfxq.html` |  | `cxDgXscj.js` | — |
| `cjcx/cjcx_cxCjxqGjh.html` |  | `cxDgXscj.js` | — |
| `cjcx/cjcx_cxCjxqView.html` |  | `cxDgXscj.js` | — |
| `cjcx/cjcx_cxDeleteXslsmxxx.html` |  | `cxDgXscj.js` | — |
| `cjcx/cjcx_cxDgXscj.html` | `?gnmkdm=N305005&doType=query&fromXh_id= ?doType=details` | `cxDgXscj.js`、`ckXsxx.js`、`jwglxt_index.js` | — |
| `cjcx/cjcx_cxDrXscjcxView.html` |  | `cxDgXscj.js` | — |
| `cjcx/cjcx_cxDrxssbExcel.html` |  | `cxDgXscj.js` | — |
| `cjcx/cjcx_cxKctkxnxqView.html` |  | `cxDgXscj.js` | — |
| `cjcx/cjcx_cxSendMessage.html` |  | `cxDgXscj.js` | — |
| `cjcx/cjcx_cxSendMessage2.html` |  | `cxDgXscj.js` | — |
| `cjcx/cjcx_cxTyxmList.html` |  | `cxDgXscj.js` | — |
| `cjcx/cjcx_cxXmblbzlist.html` |  | `cxDgXscj.js` | — |
| `cjcx/cjcx_cxXsgrcj.html` |  | `cxDgXscj.js` | ✅ POST · 7.5 KB |
| `cjcx/cjcx_cxXsxftj.html` |  | `cxDgXscj.js` | — |
| `cjcx/cjcx_cxXxCount.html` |  | `cxDgXscj.js` | — |
| `cjcx/cjcx_cxZmdyView.html` |  | `cxDgXscj.js` | — |
| `cjcx/cjcx_dcListByXs.html` |  | `cxDgXscj.js` | — |
| `cjcx/cjcx_dyList.html` |  | `cxDgXscj.js` | — |
| `cjcx/cjcx_jmclView.html` |  | `cxDgXscj.js` | — |
| `cjcx/cjcx_plgxBkxscj.html` |  | `cxDgXscj.js` | — |
| `cjcx/cjcx_sjtbXscj.html` |  | `cxDgXscj.js` | — |
| `cjcx/cjcx_xgXnxqView.html` |  | `cxDgXscj.js` | — |
| `cjcx/cjcx_xxtsjzXscj.html` |  | `cxDgXscj.js` | — |

### kcthgl（课程替代，25 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `kcthgl/kcthxxwh_cxKcthcxIndex.html` | `?gnmkdm=N151502&layout=default` | `xnkcthsq.js` | — |
| `kcthgl/xfjdthxxwh_cxXfyqjdTree.html` |  | `xnkcxfjdthsq.js`、`xwkcxfjdthsq.js` | — |
| `kcthgl/xskcthsh_cxXzKcthSq.html` |  | `xnkcthsq.js` | — |
| `kcthgl/xskcthsq_cxIfexistsXdsq.html` |  | `xnkcxfjdthsq.js` | — |
| `kcthgl/xskcthsq_cxKclist.html` | `?kcFlag=` | `xnkcthsq.js`、`xnkcxfjdthsq.js`、`xwkcxfjdthsq.js` | — |
| `kcthgl/xskcthsq_cxRevocationXwkcthjd.html` |  | `xwkcxfjdthsq.js` | — |
| `kcthgl/xskcthsq_cxSffxezybmjf.html` |  | `xnkcxfjdthsq.js` | — |
| `kcthgl/xskcthsq_cxSjkz.html` |  | `xnkcthsq.js`、`xnkcxfjdthsq.js`、`xwkcxfjdthsq.js` | — |
| `kcthgl/xskcthsq_cxsqXskcth.html` |  | `xnkcthsq.js`、`xnkcxfjdthsq.js` | — |
| `kcthgl/xskcthsq_cxTjXwkcthjd.html` |  | `xwkcxfjdthsq.js` | — |
| `kcthgl/xskcthsq_cxXnkcthsqList.html` | `?doType=query&pkey=` | `xnkcthsq.js` | ✅ POST · 222 B |
| `kcthgl/xskcthsq_cxXnkcxfjdthsqList.html` | `?doType=query&pkey=` | `xnkcxfjdthsq.js` | ✅ POST · 222 B |
| `kcthgl/xskcthsq_cxXskcthIndex.html` | `?sqlx=xnkc ?sqlx=xnkcxfjd ?sqlx=xwkcxfjd` | 菜单页、页:xskcthsq_cxXskcthIndex.html | — |
| `kcthgl/xskcthsq_cxXwkcxfjdthCheck.html` |  | `xwkcxfjdthsq.js` | — |
| `kcthgl/xskcthsq_cxXwkcxfjdthsqList.html` | `?doType=query&pkey=` | `xwkcxfjdthsq.js` | ✅ POST · 222 B |
| `kcthgl/xskcthsq_scKcthsqxx.html` | `?sqlx=xnkc ?sqlx=xnkcxfjd` | `xnkcthsq.js`、`xnkcxfjdthsq.js` | — |
| `kcthgl/xskcthsq_scXwkcthjd.html` |  | `xwkcxfjdthsq.js` | — |
| `kcthgl/xskcthsq_sqbXnkcthSqbSettingView.html` |  | `xnkcthsq.js` | — |
| `kcthgl/xskcthsq_sqbXnkcthSqbSubmit.html` |  | `xnkcthsq.js` | — |
| `kcthgl/xskcthsq_sqIfLevelRight.html` |  | `xnkcthsq.js` | — |
| `kcthgl/xskcthsq_sqXnkcthNew.html` |  | `xnkcthsq.js` | — |
| `kcthgl/xskcthsq_sqXnkcxfjdth.html` |  | `xnkcxfjdthsq.js` | — |
| `kcthgl/xskcthsq_sqXwkcxfjdth.html` |  | `xwkcxfjdthsq.js` | — |
| `kcthgl/xskcthsq_tjKcthsqxx.html` | `?sqlx=xnkc ?sqlx=xnkcxfjd` | `xnkcthsq.js`、`xnkcxfjdthsq.js` | — |
| `kcthgl/xskcthsq_xgXwkcxfjdth.html` | `?cjxfrd_id=` | `xwkcxfjdthsq.js` | — |

### xmfzgl（项目分值(创新学分)，22 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `xmfzgl/commom_cxXmflList.html` |  | `xmbmfzgl.js` | ✅ GET · 164 B |
| `xmfzgl/commom_cxXmlxList.html` |  | `xmbmfzgl.js` | — |
| `xmfzgl/xmfzbm_ckCxcydyqx.html` |  | `xmbmfzgl.js` | ✅ POST · 1 B |
| `xmfzgl/xmfzbm_ckXsxx.html` | `?xmbmqk_id=` | `xmbmfzgl.js` | — |
| `xmfzgl/xmfzbm_cxDrsbExcel1.html` |  | `xmbmfzgl.js` | — |
| `xmfzgl/xmfzbm_cxSfksq.html` |  | `xmbmfzgl.js` | — |
| `xmfzgl/xmfzbm_cxSfmzjzcs.html` |  | `xmbmfzgl.js` | — |
| `xmfzgl/xmfzbm_cxSftjpd.html` |  | `xmbmfzgl.js` | — |
| `xmfzgl/xmfzbm_cxSfzmxdx.html` |  | `xmbmfzgl.js` | — |
| `xmfzgl/xmfzbm_cxXmbmqkList.html` | `?pkey=` | `xmbmfzgl.js` | ✅ POST · 989 B |
| `xmfzgl/xmfzbm_cxXmbmXsxx.html` |  | `xmbmfzgl.js` | — |
| `xmfzgl/xmfzbm_cxXmfzbm.html` |  | `xmbmfzgl.js` | — |
| `xmfzgl/xmfzbm_cxXmfzbmIndex.html` |  | 菜单页、页:xmfzbm_cxXmfzbmIndex.html | — |
| `xmfzgl/xmfzbm_cxYhdfz.html` |  | `xmbmfzgl.js` | — |
| `xmfzgl/xmfzbm_drXmbmxxView.html` |  | `xmbmfzgl.js` | — |
| `xmfzgl/xmfzbm_sqXmfzbm.html` | `?xmfzdm_id=` | `xmbmfzgl.js` | — |
| `xmfzgl/xmfzbm_xgXmfzbm.html` | `?xmbmqk_id=` | `xmbmfzgl.js` | — |
| `xmfzgl/xmfzbm_xgXmfzbm13815.html` | `?xmbmqk_id=` | `xmbmfzgl.js` | — |
| `xmfzgl/xmxxwh_cxXmfzxxwhIndex.html` | `?doType=query` | `xmbmfzgl.js` | ✅ POST · 88.8 KB |
| `xmfzgl/xshdfzcx_ckXqxx.html` |  | `cxXshdfzcxIndex.js` | — |
| `xmfzgl/xshdfzcx_cxXshdfzcxIndex.html` | `?doType=query` | `cxXshdfzcxIndex.js`、菜单页、页:xshdfzcx_cxXshdfzcxIndex.html | ✅ POST · 336 B |
| `xmfzgl/xshdfzcx_thXmfzxx.html` |  | `cxXshdfzcxIndex.js` | — |

### xsxk（学生选课，20 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `xsxk/tjxkyzb_cxJcxxList.html` |  | `zzxkYzb.js` | — |
| `xsxk/tjxkyzb_cxSxResultTjxkYzb.html` |  | 菜单页、页:tjxkyzb_cxSxResultTjxkYzb.html | ✅ POST · 221 B |
| `xsxk/tjxkyzb_cxXkbzMsg.html` |  | `zzxkYzb.js` | — |
| `xsxk/zzxkyzb_cxBcxspkqkqr.html` |  | `zzxkYzb.js` | — |
| `xsxk/zzxkyzb_cxCheckZzxkyzbXfmcBynjzy.html` |  | `zzxkYzb.js` | — |
| `xsxk/zzxkyzb_cxKcdgxx.html` | `?kch_id=` | `zzxkYzb.js` | — |
| `xsxk/zzxkyzb_cxKcsfblhk.html` |  | `xscxbm.js` | — |
| `xsxk/zzxkyzb_cxTbXspjzt.html` |  | `zzxkYzb.js` | — |
| `xsxk/zzxkyzb_cxTskAkcgstjyxxfmxView.html` |  | `zzxkYzb.js` | — |
| `xsxk/zzxkyzb_cxXkhbxkmdList.html` |  | `zzxkYzb.js` | — |
| `xsxk/zzxkyzb_cxXspkqkqr.html` |  | `zzxkYzb.js` | — |
| `xsxk/zzxkyzb_cxYinxyixxfByKklxdm.html` |  | `zzxkYzb.js` | — |
| `xsxk/zzxkyzb_cxYinxyixxfView.html` |  | `zzxkYzb.js` | — |
| `xsxk/zzxkyzb_cxZzxkYzbChoosed.html` |  | `zzxkYzb.js` | — |
| `xsxk/zzxkyzb_cxZzxkYzbDisplay.html` |  | `zzxkYzb.js` | — |
| `xsxk/zzxkyzb_cxZzxkYzbIndex.html` | `?doType=details&gnmkdm=N253512&layout=default` | `cxXsxyqkIndex.js`、`jwglxt_index.js`、菜单页 | — |
| `xsxk/zzxkyzb_cxZzxkyzbLnyhxf.html` |  | `zzxkYzb.js` | — |
| `xsxk/zzxkyzb_cxZzxkYzbPartDisplay.html` |  | `zzxkYzb.js` | — |
| `xsxk/zzxkyzb_xkZzxkyzbQuickly.html` |  | `zzxkYzb.js` | — |
| `xsxk/zzxkyzbjk_cxJxbWithKchZzxkYzb.html` |  | `zzxkYzb.js` | — |

### xkgl（选课管理，18 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `xkgl/common_cxJsxxModel.html` |  | `zzxkYzb.js` | — |
| `xkgl/common_cxJxbrsmxIndex.html` |  | `zzxkYzb.js` | — |
| `xkgl/common_cxKcssfaFile.html` |  | `zzxkYzb.js` | — |
| `xkgl/common_cxKcxxModel.html` |  | `cxXkmdcxIndex.js`、`xskcyx.js`、`zzxkYzb.js` | — |
| `xkgl/common_cxPluginMsg.html` |  | `jquery.zftal.contact-min.js` | — |
| `xkgl/common_queryBjPaged.html` | `?localeKey=` | `zzxkYzb.js` | — |
| `xkgl/common_queryKcgsPaged.html` |  | `zzxkYzb.js` | — |
| `xkgl/common_queryKclbListPaged.html` |  | `zzxkYzb.js` | — |
| `xkgl/common_queryKcxzPaged.html` |  | `zzxkYzb.js` | — |
| `xkgl/common_queryKczPaged.html` |  | `zzxkYzb.js` | — |
| `xkgl/common_queryKkbmPaged.html` | `?localeKey=` | `zzxkYzb.js` | — |
| `xkgl/common_queryNjPaged.html` | `?njdm_id=` | `zzxkYzb.js` | — |
| `xkgl/common_querySkjcList.html` |  | `zzxkYzb.js` | — |
| `xkgl/common_queryXquListPaged.html` |  | `zzxkYzb.js` | — |
| `xkgl/common_queryXyPaged.html` | `?localeKey=` | `zzxkYzb.js` | — |
| `xkgl/common_queryYquListPaged.html` |  | `zzxkYzb.js` | — |
| `xkgl/common_queryZyfxPaged.html` | `?localeKey=` | `zzxkYzb.js` | — |
| `xkgl/common_queryZyPaged.html` | `?localeKey=` | `zzxkYzb.js` | — |

### xszzy（学生转专业，18 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `xszzy/jsxyzzytjgl_ckJsxyzzytjView.html` | `?jszytj_id=` | `xszzysq.js` | — |
| `xszzy/xszzysqgl_cxCanSelectZyView.html` |  | `xszzysq.js` | — |
| `xszzy/xszzysqgl_cxCheckSfkzc.html` |  | `xszzysq.js` | — |
| `xszzy/xszzysqgl_cxsqXszzysqxx.html` | `?xszzysq_id=` | `xszzysq.js` | — |
| `xszzy/xszzysqgl_cxTheSameXszzysqNotExist.html` |  | `xszzysq.js` | — |
| `xszzy/xszzysqgl_cxXscxsqyz.html` | `?xszzysq_id=` | `xszzysq.js` | — |
| `xszzy/xszzysqgl_cxXssfkcxsq.html` | `?xszzysq_id=` | `xszzysq.js` | — |
| `xszzy/xszzysqgl_cxXszytzsy.html` | `?xszzysq_id=` | `xszzysq.js` | — |
| `xszzy/xszzysqgl_cxXszytzxy.html` | `?xszzysq_id=` | `xszzysq.js` | — |
| `xszzy/xszzysqgl_cxXszzysqIndex.html` | `?doType=query&pkey= ?doType=details` | `xszzysq.js`、菜单页、页:xszzysqgl_cxXszzysqIndex.html | ✅ POST · 241 B |
| `xszzy/xszzysqgl_cxYzSfksb.html` |  | `xszzysq.js` | — |
| `xszzy/xszzysqgl_dcList.html` |  | `xszzysq.js` | — |
| `xszzy/xszzysqgl_qxsbXszzysqxx.html` |  | `xszzysq.js` | — |
| `xszzy/xszzysqgl_sbXszzysqtj.html` |  | `xszzysq.js` | — |
| `xszzy/xszzysqgl_sbXszzysqView.html` |  | `xszzysq.js` | — |
| `xszzy/xszzysqgl_sbXszzysqxx.html` |  | `xszzysq.js` | — |
| `xszzy/xszzysqgl_tjXszzysqxx.html` |  | `xszzysq.js` | — |
| `xszzy/xszzysqgl_xgXszzysqView.html` | `?xszzysq_id=` | `xszzysq.js` | — |

### fxgl（辅修报名，17 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `fxgl/fxbm_cxFxtblx.html` |  | `xsfxbm.js` | — |
| `fxgl/fxbm_cxSameCount.html` |  | `xsfxbm.js` | — |
| `fxgl/fxbm_cxSameTypeCount.html` |  | `xsfxbm.js` | — |
| `fxgl/fxbm_cxSftbsjn.html` |  | `xsfxbm.js` | — |
| `fxgl/fxbm_cxSftgdjks.html` |  | `xsfxbm.js` | — |
| `fxgl/fxbm_cxSftyxw.html` |  | `xsfxbm.js` | — |
| `fxgl/fxbm_cxTbyyView.html` | `?xsbm_id=` | `xsfxbm.js` | — |
| `fxgl/fxbm_cxTydl.html` |  | `xsfxbm.js` | — |
| `fxgl/fxbm_cxXsfxbmIndex.html` | `?fxlbdm=` | `xsfxbm.js`、菜单页、页:fxbm_cxXsfxbmIndex.html | — |
| `fxgl/fxbm_cxXsfxbmZt.html` |  | `xsfxbm.js` | — |
| `fxgl/fxbm_cxXssfbm.html` | `?xh_id=` | `xsfxbm.js` | — |
| `fxgl/fxbm_cxZjXsfxbmsq.html` |  | `xsfxbm.js` | — |
| `fxgl/fxbm_scQxfxtbsq.html` | `?xsbmtb_id=` | `xsfxbm.js` | — |
| `fxgl/fxbm_scXsfxbm.html` | `?xsbm_id=` | `xsfxbm.js` | — |
| `fxgl/fxbm_scXsfxtbsq.html` | `?xsbm_id=` | `xsfxbm.js` | — |
| `fxgl/fxbm_zjXsfxbm.html` |  | `xsfxbm.js` | — |
| `fxgl/fxbmkz_cxViewFxbmkz.html` |  | `xsfxbm.js` | — |

### kbcx（课表查询，17 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `kbcx/xskbcx_cxDcExcelXskb.html` | `?exceltopdf=1` | `xskbcx.js` | — |
| `kbcx/xskbcx_cxDcExcelXskblb.html` | `?doType=list` | `xskbcx.js` | — |
| `kbcx/xskbcx_cxRjc.html` |  | `xskbcx.js` | — |
| `kbcx/xskbcx_cxRsd.html` |  | `xskbcx.js` | — |
| `kbcx/xskbcx_cxXsgrkb.html` |  | `xskbcx.js` | ✅ POST · 517 B |
| `kbcx/xskbcx_cxXskbcxIndex.html` | `?gnmkdm=N253508&layout=default` | `zzxkYzb.js`、菜单页、页:xskbcx_cxXskbcxIndex.html | — |
| `kbcx/xskbcx_cxXskbPopupIndex.html` |  | `zzxkYzb.js` | — |
| `kbcx/xskbcx_cxXskbSimpleIndex.html` |  | `xskbcx.js` | — |
| `kbcx/xskbcx_cxXskbxszdxg.html` |  | `xskbcx.js` | — |
| `kbcx/xskbcx_cxXsShcPdf.html` | `?doType=table` | `xskbcx.js` | — |
| `kbcx/xskbcx_cxXsywKb.html` |  | `xskbcx.js` | — |
| `kbcx/xskbcxMobile_cxRsd.html` |  | `cxXskbcx.js` | — |
| `kbcx/xskbcxMobile_cxXsKb.html` |  | `cxXskbcx.js` | ✅ POST · 819 B |
| `kbcx/xskbcxZccx_cxLiveVideoPcView.html` |  | `cxXskbcx.js` | — |
| `kbcx/xskbcxZccx_cxXskbcxIndex.html` |  | 菜单页、页:xskbcxZccx_cxXskbcxIndex.html | — |
| `kbcx/xskbcxZccx_cxZcByXnxq.html` |  | `cxXskbcx.js` | — |
| `kbcx/xskbqr_cxXskbqrIndex.html` | `?doType=details` | `jwglxt_index.js` | — |

### bysxxcx（毕业/成绩表打印，15 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `bysxxcx/xscjdyzdcs_cxXssfkdycjd.html` |  | `cxXscjzbdyIndexXs.js` | — |
| `bysxxcx/xscjzbdy_cxDownLoadByIdIndex.html` | `?id=` | `cxXscjzbdyFunc.js` | — |
| `bysxxcx/xscjzbdy_cxGswjlx.html` |  | `cxXscjzbdyIndexXs.js`、`cxXscjzbdyFunc.js` | — |
| `bysxxcx/xscjzbdy_cxSfczbjgxs.html` |  | `cxXscjzbdyIndexXs.js` | — |
| `bysxxcx/xscjzbdy_cxSfkdycjd.html` |  | `cxXscjzbdyIndexXs.js` | — |
| `bysxxcx/xscjzbdy_cxXscjzbdyIndex.html` | `?doType=query` | `cxXscjzbdyIndexXs.js`、菜单页、页:xscjzbdy_cxXscjzbdyIndex.html | ✅ POST · 1.5 KB |
| `bysxxcx/xscjzbdy_cxXsCount.html` |  | `cxXscjzbdyIndexXs.js`、`cxXscjzbdyFunc.js` | — |
| `bysxxcx/xscjzbdy_cxXsDzyxCount.html` |  | `cxXscjzbdyIndexXs.js` | — |
| `bysxxcx/xscjzbdy_cxXspjztb.html` |  | `cxXscjzbdyIndexXs.js` | — |
| `bysxxcx/xscjzbdy_dyList.html` |  | `cxXscjzbdyIndexXs.js`、`cxXscjzbdyFunc.js`、`cxXsGrxxxgIndex.js` | — |
| `bysxxcx/xscjzbdy_dyListxszm.html` |  | `cxXscjzbdyIndexXs.js` | — |
| `bysxxcx/xscjzbdy_dyXscjzbView.html` | `?dyly=` | `cxXscjzbdyIndexXs.js`、`cxXscjzbdyFunc.js` | — |
| `bysxxcx/xscjzbdy_dyZgkydxList.html` |  | `cxXscjzbdyIndexXs.js` | — |
| `bysxxcx/xscjzbdy_qxkzBc.html` |  | `cxXscjzbdyIndexXs.js` | — |
| `bysxxcx/xscjzbdy_qxkzView.html` |  | `cxXscjzbdyIndexXs.js` | — |

### jsjxrl（教学日历，15 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `jsjxrl/jsjxrl_cxFjxx.html` |  | `jsjxrlck.js` | — |
| `jsjxrl/jsjxrl_cxJsjxrlCkIndex.html` | `?doType=` | `jsjxrlck.js`、菜单页、页:jsjxrl_cxJsjxrlCkIndex.html | ✅ POST · 13.2 KB |
| `jsjxrl/jsjxrl_cxJsjxrlckView.html` | `?jxb_id=` | `jsjxrlck.js`、`xskbcx.js` | — |
| `jsjxrl/jsjxrl_cxJsjxrlView.html` | `?jsjxrl_id=` | `jsjxrlck.js` | — |
| `jsjxrl/jsjxrl_cxJsjxrlView2.html` | `?jxb_id=` | `jsjxrlck.js` | — |
| `jsjxrl/jsjxrl_cxViewJsjxrl.html` | `?jsjxrl_id=` | `jsjxrlck.js` | — |
| `jsjxrl/jsjxrl_dcList.html` |  | `jsjxrlck.js` | — |
| `jsjxrl/jsjxrl_dcList1.html` |  | `jsjxrlck.js` | — |
| `jsjxrl/jsjxrl_pldcJxrlForWord.html` | `?gnmkdm=` | `jsjxrlck.js` | — |
| `jsjxrl/jsjxrl_pljaxzFj.html` |  | `jsjxrlck.js` | — |
| `jsjxrl/jsjxrl_plxzFj.html` |  | `jsjxrlck.js` | — |
| `jsjxrl/jsjxrl_scjxrlJxrl.html` |  | `jsjxrlck.js` | — |
| `jsjxrl/jsjxrl_scjxrlJxrlForWord.html` | `?gnmkdm=` | `jsjxrlck.js` | — |
| `jsjxrl/jsjxrl_scjxrlpdfJxrl.html` |  | `jsjxrlck.js` | — |
| `jsjxrl/jsjxrl_sjcjdc.html` |  | `jsjxrlck.js` | — |

### cdjy（场地借用(空教室)，14 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `cdjy/cdjy_cxAtyycdSchedule.html` |  | `kxcdlb.js` | — |
| `cdjy/cdjy_cxCdsfjy.html` |  | 页:cdjy_cxKxcdlb.html | — |
| `cdjy/cdjy_cxDateInforma.html` |  | `kxcdlb.js` | — |
| `cdjy/cdjy_cxDcKxcdlb.html` |  | `kxcdlb.js` | — |
| `cdjy/cdjy_cxFjsfbt.html` |  | `kxcdlb.js` | — |
| `cdjy/cdjy_cxIn24hours.html` |  | `kxcdlb.js` | — |
| `cdjy/cdjy_cxKtjc.html` |  | `kxcdlb.js` | — |
| `cdjy/cdjy_cxKxcdlb.html` | `?doType=query` | `kxcdlb.js`、菜单页、页:cdjy_cxKxcdlb.html | — |
| `cdjy/cdjy_cxQtlb.html` |  | `kxcdlb.js` | — |
| `cdjy/cdjy_cxRkbjgwhDiv.html` |  | `kxcdlb.js` | — |
| `cdjy/cdjy_cxSfkfyuy.html` |  | 页:cdjy_cxKxcdlb.html | — |
| `cdjy/cdjy_cxViewCdjy.html` | `?ywlyb_id=` | `kxcdlb.js` | — |
| `cdjy/cdjy_cxXqjc.html` |  | `kxcdlb.js` | ✅ GET · 2.1 KB |
| `cdjy/cdjy_tjKxcd.html` |  | `kxcdlb.js` | — |

### xsxy（学生学业，14 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `xsxy/xsxyqk_cxDgshCjxfrdxx.html` |  | `cxXsfxxyqkIndex.js`、`cxXsxyqkIndex.js` | — |
| `xsxy/xsxyqk_cxJdtdView.html` |  | `cxXsfxxyqkIndex.js`、`cxXsxyqkIndex.js` | — |
| `xsxy/xsxyqk_cxJxzxjhxfyqFKcxx.html` |  | `cxXsxyqkIndex.js` | ✅ POST · 2.0 KB |
| `xsxy/xsxyqk_cxJxzxjhxfyqKcxx.html` |  | `cxXsxyqkIndex.js` | ✅ POST · 11.5 KB |
| `xsxy/xsxyqk_cxJxzxjhxfyqKcxxForfx.html` |  | `cxXsfxxyqkIndex.js` | — |
| `xsxy/xsxyqk_cxKcxdxx.html` |  | `cxXsfxxyqkIndex.js`、`cxXsxyqkIndex.js` | — |
| `xsxy/xsxyqk_cxShowGpaView.html` |  | 页:xsxyqk_cxXsfxxyqkIndex.html、页:xsxyqk_cxXsxyqkIndex.html | — |
| `xsxy/xsxyqk_cxShowJqPjfView.html` |  | 页:xsxyqk_cxXsxyqkIndex.html | — |
| `xsxy/xsxyqk_cxXsfxxyqkIndex.html` | `?flg=exw ?flg=ezy` | 菜单页、页:xsxyqk_cxXsfxxyqkIndex.html | — |
| `xsxy/xsxyqk_cxXsKcthSq.html` |  | `cxXsfxxyqkIndex.js`、`cxXsxyqkIndex.js` | — |
| `xsxy/xsxyqk_cxXsxyqkIndex.html` | `?gnmkdm=N105515 ?gnmkdm=N105515&layout=default ?echarts=1` | `zzxkYzb.js`、`jwglxt_index.js`、菜单页 | — |
| `xsxy/xsxyqk_cxXwtdView.html` |  | `cxXsfxxyqkIndex.js`、`cxXsxyqkIndex.js` | — |
| `xsxy/xsxyqk_cxZgzsInfo.html` |  | `cxXsxyqkIndex.js` | — |
| `xsxy/xsxyqk_sqbBysqbSubmit.html` |  | `cxXsfxxyqkIndex.js`、`cxXsxyqkIndex.js` | — |

### jxxxygl（教学信息反馈，12 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `jxxxygl/jxxxfk_cxClyjlistIndex.html` | `?doType=query` | `cxJxxxfkIndex.js` | — |
| `jxxxygl/jxxxfk_cxIsAllowClick.html` |  | `cxJxxxfkIndex.js` | — |
| `jxxxygl/jxxxfk_cxJxxxfkIndex.html` | `?doType=query` | `cxJxxxfkIndex.js`、菜单页、页:jxxxfk_cxJxxxfkIndex.html | ✅ POST · 219 B |
| `jxxxygl/jxxxfk_cxJxxxfkIndex2.html` | `?doType=query` | `cxJxxxfkIndex.js` | — |
| `jxxxygl/jxxxfk_cxScfj.html` | `?jxxxyjfk_id=` | `cxJxxxfkIndex.js` | — |
| `jxxxygl/jxxxfk_cxScyjclfj.html` | `?jxxxyjfkclb_id=` | `cxJxxxfkIndex.js` | — |
| `jxxxygl/jxxxfk_cxSfkpj.html` | `?jxxxyjfkclb_id=` | `cxJxxxfkIndex.js` | — |
| `jxxxygl/jxxxfk_dcList.html` |  | `cxJxxxfkIndex.js` | — |
| `jxxxygl/jxxxfk_fkxxJxxxfkView.html` | `?csrftoken=` | `cxJxxxfkIndex.js` | — |
| `jxxxygl/jxxxfk_pjyjclJxxxPjView.html` | `?jxxxyjfkclb_id=` | `cxJxxxfkIndex.js` | — |
| `jxxxygl/jxxxfk_scJxxxfk.html` |  | `cxJxxxfkIndex.js` | — |
| `jxxxygl/jxxxfk_scJxxxfk2.html` |  | `cxJxxxfkIndex.js` | — |

### kwgl（考试管理，12 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `kwgl/kscx_cxDyKsapylb.html` |  | `cxXsksxxIndex.js` | — |
| `kwgl/kscx_cxDyKsjcb.html` |  | `cxXsksxxIndex.js` | — |
| `kwgl/kscx_cxDyView.html` |  | `cxXsksxxIndex.js` | — |
| `kwgl/kscx_cxKssjByKsmc.html` |  | `cxXsksxxIndex.js` | — |
| `kwgl/kscx_cxWpkskcList.html` | `?doType=query` | `cxXsksxxIndex.js` | — |
| `kwgl/kscx_cxXsksxxIndex.html` | `?doType=query` | `cxXsksxxIndex.js`、菜单页、页:kscx_cxXsksxxIndex.html | ✅ POST · 3.9 KB |
| `kwgl/kscx_cxXsList.html` |  | `cxXsksxxIndex.js` | — |
| `kwgl/kscx_cxXsListView.html` | `?dylx=` | `cxXsksxxIndex.js` | — |
| `kwgl/kscx_cxZkzdyjlBc.html` |  | `cxXsksxxIndex.js` | — |
| `kwgl/kscx_cxZkzZysxView.html` |  | `cxXsksxxIndex.js` | — |
| `kwgl/kscx_dcXsksxxList.html` |  | `cxXsksxxIndex.js` | — |
| `kwgl/kscx_ylXskskbdyIndex.html` |  | `cxXsksxxIndex.js` | — |

### cjpmtj（成绩排名统计，10 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `cjpmtj/cjpmtj_cxDlzycheck.html` |  | `cxLnCjpmtjIndex.js` | — |
| `cjpmtj/cjpmtj_cxLncjPmtj.html` |  | `cxLnCjpmtjIndex.js` | — |
| `cjpmtj/cjpmtj_cxLnCjpmtjIndex.html` | `?doType=query` | `cxLnCjpmtjIndex.js`、菜单页、页:cjpmtj_cxLnCjpmtjIndex.html | — |
| `cjpmtj/cjpmtj_cxPjxfjdpmcxIndex.html` | `?doType=query` | `cxPjxfjdpmcxIndex.js`、菜单页、页:cjpmtj_cxPjxfjdpmcxIndex.html | — |
| `cjpmtj/cjpmtj_cxXsCount.html` |  | `cxLnCjpmtjIndex.js` | — |
| `cjpmtj/cjpmtj_dcLnCjpmsj.html` |  | `cxLnCjpmtjIndex.js` | — |
| `cjpmtj/cjpmtj_dyJfzmView.html` |  | `cxLnCjpmtjIndex.js` | — |
| `cjpmtj/cjpmtj_dyList.html` |  | `cxLnCjpmtjIndex.js` | — |
| `cjpmtj/cjpmtj_dyPjxfjdzm.html` |  | `cxPjxfjdpmcxIndex.js` | — |
| `cjpmtj/cjpmtj_zmdyCjpm.html` |  | `cxLnCjpmtjIndex.js` | — |

### jxzxjhgl（教学执行计划，10 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `jxzxjhgl/jxzxjhck_cxJxzxjhckIndex.html` | `?doType=query` | `jxzxjhck.js`、菜单页、页:jxzxjhck_cxJxzxjhckIndex.html | ✅ POST · 无响应体 |
| `jxzxjhgl/jxzxjhck_cxJxzxjhxdyqIndex.html` |  | `jxzxjhck.js` | — |
| `jxzxjhgl/jxzxjhck_dcJxzxjhckIndex.html` |  | `jxzxjhck.js` | — |
| `jxzxjhgl/jxzxjhkcxx_cxJxzxjhkcxxIndex.html` | `?doType=query` | `jxzxjhck.js` | — |
| `jxzxjhgl/jxzxjhkcxx_dcJxzxjhkcxxIndex.html` |  | `jxzxjhck.js` | — |
| `jxzxjhgl/jxzxjhxxwh_cxBjxx.html` | `?jxzxjhxx_id=` | `jxzxjhck.js` | — |
| `jxzxjhgl/jxzxjhxxwh_cxDyJxzxjhxx.html` |  | `jxzxjhck.js`、`ckXsxx.js` | — |
| `jxzxjhgl/jxzxjhxxwh_cxJxzxjhxxwhIndex.html` |  | 页:jxzxjhck_cxJxzxjhckIndex.html | — |
| `jxzxjhgl/jxzxjhxxwh_cxXsyxxfwhIndex.html` | `?doType=query` | `JxzxjhCommonUtils.js` | — |
| `jxzxjhgl/jxzxjhxxwh_cxZyfxxx.html` | `?jxzxjhxx_id=` | `jxzxjhck.js` | — |

### kcyx（课程预选，9 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `kcyx/kcyx_cxOpenMkOrNot.html` |  | `xskcyx.js` | — |
| `kcyx/kcyx_cxYdjcPage.html` | `?mkids=` | `xskcyx.js` | — |
| `kcyx/kcyx_cxYxkcChoosed.html` |  | `xskcyx.js` | — |
| `kcyx/kcyx_cxYxkcIndex.html` | `?doType=details` | 菜单页、页:kcyx_cxYxkcIndex.html | — |
| `kcyx/kcyx_cxYxkcListIndex.html` |  | `xskcyx.js` | — |
| `kcyx/kcyx_cxYxkcSaveOrder.html` |  | `xskcyx.js` | — |
| `kcyx/kcyx_tuikScYxkc.html` |  | `xskcyx.js` | — |
| `kcyx/kcyx_xkBcYxkc.html` |  | `xskcyx.js` | — |
| `kcyx/kcyx_xkBcYxkcPl.html` |  | `xskcyx.js` | — |

### xjyd（学籍异动，9 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `xjyd/xjydcx_cxXjydcx.html` | `?gnmkdm=N102015&layout=default` | 菜单页 | — |
| `xjyd/xjydlbyywh_cxXjydlbyywhIndex.html` | `?gnmkdm=N102003&layout=default` | 菜单页 | — |
| `xjyd/xjydsh_cxXjydsh.html` | `?gnmkdm=N102010&layout=default` | 菜单页 | — |
| `xjyd/xjydsq_cxXjydsq.html` | `?doType=query&shzt=3&xh_id=${xh_id}&fromXh_id=${fromXh_id} ?doType=details&gnmkdm=N102020&layout=default` | `ckXsxx.js`、菜单页 | — |
| `xjyd/xjydsz_cxXjydsz.html` | `?gnmkdm=N102005&layout=default` | 菜单页 | — |
| `xjyd/xjydtj_cxXjydtjxyIndex.html` | `?gnmkdm=N102030&layout=default` | 菜单页 | — |
| `xjyd/xjydwh_cxXjydwhIndex.html` | `?gnmkdm=N102008&layout=default` | 菜单页 | — |
| `xjyd/xsSdsh_cxXjydshShjt.html` | `?gnmkdm=N102013&layout=default` | 菜单页 | — |
| `xjyd/xsSdsq_cxXjydsqShjt.html` | `?doType=details&gnmkdm=N102025&layout=default` | 菜单页 | — |

### xkcx（选课查询，8 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `xkcx/tsxxcx_cxTsxxkcjd.html` | `?gnmkdm=N154675&layout=default` | `zzxkYzb.js` | — |
| `xkcx/xkmdcx_cxXkmdcxIndex.html` | `?doType=query` | `cxXkmdcxIndex.js`、菜单页、页:xkmdcx_cxXkmdcxIndex.html | — |
| `xkcx/xkmdcx_cxXkxfhtkqkIndex.html` | `?doType=query` | `cxXkxfhtkqkIndex.js`、菜单页、页:xkmdcx_cxXkxfhtkqkIndex.html | ✅ POST · 535 B |
| `xkcx/xkmdcx_cxXsbjView.html` |  | `cxXkmdcxIndex.js`、`cxXsksxxIndex.js` | — |
| `xkcx/xkmdcx_cxXstkqkView.html` |  | `cxXkxfhtkqkIndex.js` | — |
| `xkcx/xkmdcx_cxXsxfInfo.html` |  | `cxXkmdcxIndex.js` | — |
| `xkcx/xkmdcx_dcList.html` |  | `cxXkmdcxIndex.js` | — |
| `xkcx/xkmdcx_dcXkxfhtkqkList.html` |  | `cxXkxfhtkqkIndex.js` | — |

### paycenter（支付中心，7 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `paycenter/paycenter_cxGrjfIndex.html` | `?gnmkdm=N0185&layout=default&hbjf=1&ywdm=09 ?gnmkdm=N0185&layout=default` | `zzxkYzb.js`、`xscxbm.js` | — |
| `paycenter/paycenter_cxPayChooseIndex.html` | `?order_flag=1&` | `xscxbm.js` | — |
| `paycenter/paycenter_cxPayMessage.html` |  | `cxXscjzbdyIndexXs.js`、`xscxbm.js` | — |
| `paycenter/paycenter_cxPayResultById.html` |  | `cxXscjzbdyIndexXs.js` | — |
| `paycenter/paycenter_cxRollBackPayStatus.html` |  | `xscxbm.js` | — |
| `paycenter/paycenter_cxSdtjcxxk.html` |  | `xscxbm.js` | — |
| `paycenter/paycenter_payRedirectCloud.html` |  | `cxXscjzbdyIndexXs.js` | — |

### query（通用查询，7 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `query/query_cxEjjxcdlbList.html` |  | `kxcdlb.js` | ✅ GET · 2 B |
| `query/query_cxFckContent.html` |  | `jxzxjhck.js`、`cxXkmdcxIndex.js`、`jxrwxmbm.js` | — |
| `query/query_cxJxlList.html` |  | `cxXsksxxIndex.js` | — |
| `query/query_cxSpYwdmExist.html` |  | `jquery.zftal.contact-min.js` | — |
| `query/query_cxSpYwdmExist2.html` |  | `jquery.zftal.contact-min.js` | — |
| `query/query_cxToEditFck.html` |  | `cxJwglxtZxwdIndex.js`、`JxzxjhCommonUtils.js` | — |
| `query/query_cxXqList.html` | `?sfky=1` | `zzxkYzb.js` | — |

### kbdy2（辅修二学位课表，5 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `kbdy2/fxzykbdy_cxDcExcelFxzykb.html` |  | `fxzykbdy.js` | — |
| `kbdy2/fxzykbdy_cxFxzyKbdyIndex.html` | `?kklxdm=03` | 菜单页、页:fxzykbdy_cxFxzyKbdyIndex.html | — |
| `kbdy2/fxzykbdy_cxFxzyKbdyTjkbList.html` |  | `fxzykbdy.js` | — |
| `kbdy2/fxzykbdy_ylFxzykbdyIndex.html` |  | `fxzykbdy.js` | — |
| `kbdy2/xykbdy_cxRedirectPathForShdx.html` |  | `xskbcx.js` | — |

### design（自定义查询，4 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `design/funcData_cxFuncDataList.html` | `?func_widget_guid=<func_widget_guid>` | `N219904-cx-min.js` | — |
| `design/funcData_dcFuncDataList.html` | `?func_widget_guid=` | `N219904-cx-min.js` | — |
| `design/viewFunc_cxDesignFuncPageIndex.html` |  | 菜单页、页:viewFunc_cxDesignFuncPageIndex.html | — |
| `design/viewReport_cxFineReportViewIndex.html` | `?reportID=` | `jquery.zftal.contact-min.js` | — |

### sp（其他，4 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `sp/spSetting_cxLcgz.html` |  | `jquery.zftal.contact-min.js` | — |
| `sp/spSetting_cxPlshPage.html` |  | `JxzxjhCommonUtils.js` | — |
| `sp/spSetting_cxSelectBusiness.html` |  | `jquery.zftal.contact-min.js` | — |
| `sp/spSetting_cxToShPage.html` | `?id=${id}&nodeId=${nodeId}` | `JxzxjhCommonUtils.js` | — |

### xyyjgl（学业预警管理，4 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `xyyjgl/xyyj_cxXsbyjcbIndex.html` | `?xh_id=` | `ckXsxx.js` | — |
| `xyyjgl/xyyj_cxXsxyxxLbIndex2.html` |  | `ckXsxx.js` | — |
| `xyyjgl/xyyj_cxZjxgsfyd.html` | `?key=` | `jwglxt_index.js`、页:xsxyqk_cxXsxyqkIndex.html | — |
| `xyyjgl/xyyjMobile_cxXygzfxforXsPcIndex.html` | `?gnmkdm=N551253&layout=default` | `jwglxt_index.js` | — |

### cxkccx（重修课程查询，3 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `cxkccx/cxkccx_cxCxkccxIndex.html` | `?doType=query` | `cxCxkccxIndex.js`、菜单页、页:cxkccx_cxCxkccxIndex.html | — |
| `cxkccx/cxkccx_cxYkkjxbxq.html` |  | `cxCxkccxIndex.js` | — |
| `cxkccx/cxkccx_dcList.html` |  | `cxCxkccxIndex.js` | — |

### jxbpjgl（其他，3 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `jxbpjgl/ddpjkc_cxDdpjkcIndex.html` |  | `jwglxt_index.js` | — |
| `jxbpjgl/ldpjkc_cxLdpjkcIndex.html` |  | `jwglxt_index.js` | — |
| `jxbpjgl/thpjkc_cxThpjkcIndex.html` |  | `jwglxt_index.js` | — |

### jxjhgl（教学计划公共，3 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `jxjhgl/common_cxKcJbxx.html` | `?id=` | `jxzxjhck.js`、`cxXsfxxyqkIndex.js`、`xnkcthsq.js` | — |
| `jxjhgl/common_cxLoadedDialogPageLocal.html` | `?targetFilePath=${Objects.requireNonNull(targetFilePath ?targetFilePath=${pathLocal}` | `JxzxjhCommonUtils.js`、`Combination.js` | — |
| `jxjhgl/common_cxXxdm.html` |  | `Combination.js` | ✅ GET · 7 B |

### kckgl（课程大纲，3 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `kckgl/kcdgsq_cxFjxx.html` |  | `jxzxjhck.js`、`cxXkmdcxIndex.js` | — |
| `kckgl/kcdgwh_ckKcdgxx.html` | `?kch_id=` | `zzxkYzb.js` | — |
| `kckgl/kcjbxxwh_cxJglsxj.html` |  | `cxDgXscj.js`、`cxXsksxxIndex.js` | — |

### zdytj（专业分流统计，3 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `zdytj/zdytj_bcYhcxtjpzjmx.html` | `?gnmkdm=` | `index.js` | — |
| `zdytj/zdytj_cxYhcxtjpzList.html` | `?gnmkdm=` | `index.js` | — |
| `zdytj/zdytj_cxYhcxtjpzView.html` |  | `index.js` | — |

### bygl（毕业审核，2 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `bygl/bysh_cxByshjgHcIndex.html` |  | `cxByshjgHcIndex.js`、菜单页、页:bysh_cxByshjgHcIndex.html | ✅ POST · 4 B |
| `bygl/bysh_tjByhcfkxx.html` |  | `cxByshjgHcIndex.js` | — |

### cjtjfx（成绩统计分析，2 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `cjtjfx/cjjdtj_cxDrsbExcel.html` |  | `cxXsksxxIndex.js` | — |
| `cjtjfx/cjjdtj_cxDrXsmdView.html` |  | `cxXsksxxIndex.js` | — |

### combbdy（通用表单查看，2 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `combbdy/combbdy_cxBbgsxx.html` |  | `jquery.zftal.contact-min.js` | — |
| `combbdy/combbdy_cxGsxzView.html` |  | `cxXsGrxxxgIndex.js`、`xszzysq.js` | — |

### jssygl（培养方案课表(师)，2 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `jssygl/sykbcx_cxKfxSykbcxIndex.html` | `?doType=query&gnmkdm=N704551` | `xskbcx.js` | ✅ POST · 9 B |
| `jssygl/sykbcx_dcKfxSykbList.html` |  | `xskbcx.js` | — |

### kwxxcx（考务信息查询，2 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `kwxxcx/kszkzdy_cxSjkzOfGncz4Check.html` |  | `xnkcthsq.js`、`xnkcxfjdthsq.js` | — |
| `kwxxcx/kszkzdy_cxSjkzOfKcxfjdCheck.html` |  | `xnkcxfjdthsq.js`、`xwkcxfjdthsq.js` | — |

### lcgl（流程管理，2 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `lcgl/lcgl_cxTzlj_design.html` | `?gnmkdm=N0261` | 菜单页 | — |
| `lcgl/lcgl_cxTzlj.html` | `?pageStyle=` | 菜单页 | — |

### mxdx（免修/学分认定，2 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `mxdx/mxdx_cxMxdx.html` | `?yw_id=` | `cxDgXscj.js` | — |
| `mxdx/mxdx_cxMxdxView.html` | `?yw_id=` | `xmbmfzgl.js` | — |

### pkglcommon（排课公共，2 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `pkglcommon/common_cxJcdesc.html` |  | `kxcdlb.js` | — |
| `pkglcommon/common_cxZcdesc.html` |  | `kxcdlb.js` | — |

### pyfagl（培养方案，2 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `pyfagl/pyfaxfyq_cxKczIndex.html` |  | `JxzxjhCommonUtils.js` | — |
| `pyfagl/pyfaxxck_dyPyfaxx.html` | `?id=` | `ckXsxx.js` | — |

### xjyj（学籍预警，2 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `xjyj/xjyj_cxXjyjIndex.html` | `?gnmkdm=N105505&layout=default` | `jwglxt_index.js`、菜单页、页:xjyj_cxXjyjIndex.html | — |
| `xjyj/xjyj_cxXjyjjdlb.html` |  | `cxXjyj.js` | ✅ POST · 无响应体 |

### xsjcgl（学生奖惩，2 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `xsjcgl/jlxxwh_getXsJlxx.html` | `?xh_id=${xh_id}&fromXh_id=${fromXh_id}` | `ckXsxx.js` | — |
| `xsjcgl/xscfxxwh_getXsCfxx.html` | `?xh_id=${xh_id}&fromXh_id=${fromXh_id}` | `ckXsxx.js` | — |

### xssygl（培养方案课表(生)，2 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `xssygl/sykbcx_cxSykbcxxsIndex.html` | `?doType=query` | `xskbcx.js` | ✅ POST · 219 B |
| `xssygl/sykbcx_dcSykbList.html` |  | `xskbcx.js` | — |

### xyyjjk（学业预警监看，2 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `xyyjjk/xyyjclcx_cxXyyjclcxxsIndex.html` |  | 菜单页、页:xyyjclcx_cxXyyjclcxxsIndex.html | — |
| `xyyjjk/xyyjtjcl_cxXsyjtjXq2.html` | `?gnmkdm=N100801&cxly=1&id=` | 页:xyyjclcx_cxXyyjclcxxsIndex.html | — |

### cjxfrdgl（成绩学分认定，1 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `cjxfrdgl/cjxfrdsq_cxCjxfrdsq.html` | `?doType=details` | 菜单页、页:cjxfrdsq_cxCjxfrdsq.html | — |

### commonShow（公共组件，1 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `commonShow/show_cxMhpf.html` |  | 菜单页、页:jxzxjhck_cxJxzxjhckIndex.html、页:xjyj_cxXjyjIndex.html | — |

### grid（其他，1 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `grid/grid_cxCommonSelect.html` |  | `jquery.zftal.contact-min.js` | — |

### jcgl（其他，1 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `jcgl/common_cxCommonJcSelect.html` |  | `jquery.zftal.contact-min.js` | — |

### jcjsgl（其他，1 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `jcjsgl/xsjs_cxJcfyqrIndex.html` | `?gnmkdm=N758066&layout=default` | `jwglxt_index.js` | — |

### jcydgl（其他，1 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `jcydgl/xsjcyd_cxXsjcydIndex.html` |  | `jwglxt_index.js` | — |

### jczdgl（其他，1 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `jczdgl/jhjczdsq_cxJhjczdsqIndex.html` |  | `jwglxt_index.js` | — |

### jkap（其他，1 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `jkap/ksjkxxcx_cxKsjkxxcxIndex.html` | `?doType=details` | `jwglxt_index.js` | — |

### jxdmgl（考勤管理，1 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `jxdmgl/kqsys_cxSskqIndex.html` | `?gnmkdm=N254395&layout=default&hasHeader=true` | `cxXskbcx.js` | — |

### jzgl（其他，1 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `jzgl/skxxMobile_cxRsdjc.html` |  | `cxXskbcx.js` | — |

### kkqkcx（开课学时查询，1 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `kkqkcx/kkqkcx_cxKcxsxxGJH.html` |  | `jxzxjhck.js` | ✅ POST · 1.6 KB |

### ksglcommon（其他，1 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `ksglcommon/common_cxKsmcByXnxq.html` |  | `cxXsksxxIndex.js` | — |

### licenses（授权，1 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `licenses/gpl.html` |  | `zh_CN.js` | — |

### pkglmd（排课名单，1 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `pkglmd/kbdymd_shcpdfJskb.html` | `?doType=list` | 页:jxzxjhck_cxJxzxjhckIndex.html、页:xjyj_cxXjyjIndex.html、页:bysh_cxByshjgHcIndex.html | — |

### qnjspxgl（其他，1 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `qnjspxgl/pxhdbm_cxPxhdbmIndex.html` |  | `jwglxt_index.js` | — |

### report（其他，1 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `report/report_cxFineReportViewIndex.html` | `?reportID=` | `jquery.zftal.contact-min.js` | — |

### xjgl（学籍管理，1 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `xjgl/xzxsmdgl_cxCheckXzxsmd.html` |  | `xsfxbm.js`、`xszzysq.js` | — |

### xkgzsz（选课规则设置，1 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `xkgzsz/jbxkgzsz_cxJbxkgzsz.html` |  | `zzxkYzb.js` | — |

### xspjgl（其他，1 条）

| 接口（相对 jw 根） | 已知 query | 出现位置 | 实测 |
|---|---|---|---|
| `xspjgl/xspj_cxXspjIndex.html` | `?doType=details` | `jwglxt_index.js` | — |

## 6. 参考实现与常见功能对接建议

以下以 HiSchedule 的开源实现（`app/src/main/java/com/hischedule/app/scraper/`）为例，列出各功能用到的接口与实测结论；自行实现时可只参考接口与参数，不必照搬代码结构。

| 功能模块 | 已接入的接口 | 实测结论 |
|---|---|---|
| `JwSchools.kt` | `wfw`：`apiBase=https://wfw.gdou.edu.cn/https://jw.gdou.edu.cn`、`casBase=https://wfw.gdou.edu.cn/authserver`；`campus`：`https://jw.gdou.edu.cn`；`GDOU_SERVICE=https://jw.gdou.edu.cn/sso/jziotlogin` | 完全正确；校外只走 wfw |
| `JwNativeRouter.kt` | 探针 `GET /xtgl/login_slogin.html` | 正确（已登录返回首页/框架，未登录返回 CAS 登录页） |
| `JwNativeSession.kt` | CAS 登录、`reAuthCheck`/`dynamicCode`、预热 `/kbcx/xskbcxMobile_cxXskbcxIndex.html` | 正确 |
| `JwNativeSync.kt` | 课表 `POST /kbcx/xskbcxMobile_cxXsKb.html?sf_request_type=ajax`（body `xnm&xqm&kzlx=ck`）；校历 `POST /kbcx/xskbcxMobile_cxZc.html` | 实测另有等价口径：`/kbcx/xskbcxMobile_cxXsKb.html?gnmkdm=N2154`，body `xnm=2026&xqm=3&zs=1&kblx=1&doType=app&xh=`（与移动端页面一致）。两者返回结构相同（`kbList`、`xsxx`、`rqazcList`、`xqjmcMap` 等）。桌面版 `/kbcx/xskbcx_cxXsgrkb.html?gnmkdm=N2151`（body `xnm&xqm&kzlx=ck&xsdm=&kclbdm=&kclxdm=`）也可用，`kbList` 字段与移动端一致、另多 `sjkList`（实践课）、`pkbj/oldjc/oldzc` 等 |
| `JwExamGradeSync.kt` | 考试 `kscx_cxXsksxxIndex.html?doType=query&gnmkdm=N358105`（备选 `N358110`、`kscx_cxXsksxx.html`）；成绩 `cjcx_cxXsgrcj.html?doType=query&gnmkdm=N305005`（备选 `cjcx_cxDgXscj.html`）；详情 `cjcx_cxCjxqGjh.html?gnmkdm=N305005`、`cjcx_cxXsgrcjDetail.html?gnmkdm=N305005`；探针 `xsxxxggl/xsxxwh_cxCkDgxsxx.html?gnmkdm=N100801` | 均实测存在且 200。补充：`xnm/xqm`（`xqm=3` 第 1 学期、`xqm=12` 第 2 学期）；成绩可选 `sfzgcj`/`cxbkjgcj`/`kcbj`；考试可选 `ksmcdmb_id`/`kch`/`kc`/`ksrq`/`kkbm_id` |
| `JwProfileSync.kt` | `GET /xsxxxggl/xsxxwh_cxCkDgxsxx.html?gnmkdm=N100801` | 正确（GET 无参取本人学籍；页面脚本为 POST 带 `xh_id/xh_id_code/fromXh_id/xnm/xqm`，可作兜底）；白名单只取 `xm/jg_id/zyh_id/bh_id/njdm_id`；页面另有 `xsgrxxwh_cxXsgrxx.html?gnmkdm=N100801&layout=default`（82KB 纯静态学籍页）可作补充 |
| `JwEmptyRoomSync.kt` | `GET /cdjy/cdjy_cxKxcdlb.html?gnmkdm=N2155&layout=default`；`POST /cdjy/cdjy_cxKxcdlb.html?doType=query&gnmkdm=N2155`；`GET /cdjy/cdjyMobile_cxXqlhList.html`（`xqh_id` → `[{JXLDM,JXLMC}]`） | 正确。**新发现**：桌面端 `GET /cdjy/cdjy_cxXqjc.html?xqh_id=1&xnm=2026&xqm=3&gnmkdm=N2155` 直接返回 `{lhList:[{XQH_ID,JXLDM,JXLMC},...]}`（全校楼栋+节次信息），可替代移动端楼栋接口或做双通道兜底；查询参数口径：`xnm,xqm,xqh_id,lh,cdlb_id,cdejlb_id,qszws,jszws,cdmc,jyfs,cdjylx,zcd(周次位掩码),xqj("1,3,5"),jcd(节次位掩码),sfkjy,sfbhkc` |

### 6.1 客户端实现建议（低风险）

1. **成绩详情**：`cjcx_cxCjxqGjh.html` 只是 HTML 片段，建议配合 §4.3 的列表字段（`jxb_id/kch_id/xnm/xqm`）传参，避免只靠 `fromXh_id`。
2. **课表字段冗余**：桌面/移动端 `kbList` 都返回 `zcmc`（可读周次文本）、`zcd`（位掩码）、`xqj`、`jcs`、`cdmc`、`jgh`、`xm`、`jxbmc`、`xf`、`kcbj`、`kcxszc/kcxz`，无需再从页面 DOM 反解。
3. **空学期识别**：`xsxx.KCMS`（课程门数）+ `kbList.length` 可快速判断“有课学期”，减少逐学期全量拉取。
4. **字段一致性**：列表类返回里夹带 `queryModel`、`userModel`、`date/dateDigit/...` 模板键，解析时按白名单取业务键即可。

### 6.2 常见业务能力与推荐接口（均已实测或抓到请求）

| 优先级 | 能力 | 接口 | 说明 |
|---|---|---|---|
| P0 | 平均学分绩点排名（含排名/人数） | `POST /cjpmtj/cjpmtj_cxPjxfjdpmcxIndex.html?doType=query&gnmkdm=N309106` | 参数 `qsXnxq,zzXnxq,cjxzm,tjfw,cjbjArr`；jqGrid 结构 |
| P0 | 学业情况（培养方案节点 + 已修/未修课程） | 页面 `GET /xsxy/xsxyqk_cxXsxyqkIndex.html?echarts=1&gnmkdm=N105515&layout=default`；节点课程 `POST /xsxy/xsxyqk_cxJxzxjhxfyqKcxx.html`、`...FKcxx.html`，body `fromXh_id=&xfyqjd_id=&xh_id=` | 页面 960 KB 内嵌节点树（节点 ID、要求学分、学分统计），节点课程为 JSON 数组；可直接做“学分进度/还差哪些课” |
| P0 | 选课学分及退课情况 | `POST /xkcx/xkmdcx_cxXkxfhtkqkIndex.html?doType=query&gnmkdm=N255076`，body `xnm&xqm` + `queryModel.showCount=10000` | 已选课程、学分、选课时间、退课标记；字段 `xf,kklxmc,kch,kcmc,xnmc,xqmc,xksj,cxbj` |
| P0 | 筛除结果 | `POST /xsxk/tjxkyzb_cxSxResultTjxkYzb.html?doType=query&gnmkdm=N253513` | 空结果也是正常 200 |
| P1 | 考试/成绩总表（打印版） | `POST /bysxxcx/xscjzbdy_cxXscjzbdyIndex.html?doType=query&gnmkdm=N558020` | 字段含 `bh,bynf,byrq,cjzsm` 等 |
| P1 | 历年成绩排名 | `POST /cjpmtj/cjpmtj_cxLnCjpmtjIndex.html?doType=query&gnmkdm=N309110` | 参数 `xnm,xqm,jg_id,njdm_id,zyh_id,bh_id,xh,tjlx,...` |
| P1 | 教学日历 | `POST /jsjxrl/jsjxrl_cxJsjxrlCkIndex.html?doType=query&gnmkdm=N155015` | 11 条/学期，`jsjxrl_id,jxb_id,kcmc,jxbzc,sksj,jxdd` |
| P1 | 创新创业学分 | `POST /xmfzgl/xshdfzcx_cxXshdfzcxIndex.html?doType=query&gnmkdm=N4780` | 字段 `sjyxfz,zgfzyq,cj,xmlbmc` |
| P1 | 毕业审核结果 | `POST /bygl/bysh_cxByshjgHcIndex.html?gnmkdm=N105508`，body `bynd=<年>&doType=query` | 需毕业年份 |
| P1 | 学籍预警 | `POST /xjyj/xjyj_cxXjyjjdlb.html?gnmkdm=N105505`，body `jg_id&njdm_id&zyh_id` | 同 `comm_cxZydmList` 配套 |
| P1 | 教学执行计划（培养方案） | `POST /jxzxjhgl/jxzxjhck_cxJxzxjhckIndex.html?doType=query&gnmkdm=N153540`，body `jg_id&njdm_id&dlbs&zyh_id&currentPage_cx=` + jqGrid | 响应慢，超时设 ≥ 20s；返回 38 个字段（见 §4.9） |
| P2 | 教学日历/调停课/课程信息弹窗 | `jxjhgl/common_cxKcJbxx.html?id=<kch_id>` | HTML 片段 |
| P2 | 选课（预选/自主选课） | `xkcx/xkmdcx` / `kcyx/kcyx_cxYxkcIndex.html` / `xsxk/zzxkyzb_cxZzxkYzbIndex.html` | 依赖学期开放与选课轮次，写操作未验证，不建议自动提交 |

### 6.3 对接注意事项

- 所有原生请求复用同一 `CookieJar`（`JwNativeSession`），请求头带 `X-Requested-With: XMLHttpRequest`；缺失该头时部分接口返回登录页或错误页。
- `POST` 表单必须 `application/x-www-form-urlencoded; charset=UTF-8`，不能发 JSON。
- 页面类接口（不带 `doType=query` 的 `.html`）返回的是 HTML/片段，不要用 `JSONObject` 直解；`doType=query` 才基本是 JSON。
- 返回非 JSON 时按“会话失效/无权限/错误页”分类抛错：含 `authserver` → 重新登录；含 `错误提示`/`exception-error.js` → 接口参数问题；`没有访问权限` → 权限问题。
- 并发：同一会话下避免并发 >2（教务对并发敏感，建议错开或串行请求）。
- 学期口径统一用 `xnm`=起始年（如 2026），`xqm`=3（第 1 学期）/ 12（第 2 学期）。

---

## 7. 采集局限、异常与清理

### 7.1 观测到的异常

| 现象 | 接口 | 说明 |
|---|---|---|
| 响应极慢/抓包窗口内不完成 | `POST /jxzxjhgl/jxzxjhck_cxJxzxjhckIndex.html?doType=query&gnmkdm=N153540` | 页面网格最终能渲染（本次在页内直接用 jQuery 读到 1 行 38 列），但采集过程中两次在该页因请求长时间 pending 导致会话捕获失败。结论：**客户端超时 ≥ 20~30 s，别用短超时** |
| 无权限 | `POST https://wfw.gdou.edu.cn/jssygl/sykbcx_cxKfxSykbcxIndex.html?doType=query&gnmkdm=N704551` | 返回纯文本 `"没有访问权限!"`（学生角色） |
| 响应慢、未落盘 | `POST /xjyj/xjyj_cxXjyjjdlb.html?gnmkdm=N105505`、`POST /jxrwbmgl/jxrwxmbm_cxJxrwxmbmList.html?pkey=&gnmkdm=N2511` | 请求体已抓到（即参数准确），响应在抓包窗口内未返回 |
| 错误页 | `GET/POST` 带错参数时 | HTTP 200 + `<title>错误提示</title>` HTML（例如在页面内重放 `jxzxjhck` 查询时 `sortName=%2B` 与页面数据不一致会报错）；按非 JSON 处理 |
| 无数据 | `xssygl/sykbcx_cxSykbcxxsIndex.html`、`tjxkyzb_cxSxResultTjxkYzb.html`、`cxbm_*`、`xkmdcx_cxXkxfhtkqkIndex`（2026-2 学期） | 正常 200 + `items:[]` |
| 页面直接 goto 报错 | 所有菜单页 | 必须带 `&layout=default`（openWin 默认附加）；否则 32 个 `jQuery is not defined` 且按钮无请求 |

### 7.2 范围与局限

- 本图覆盖 **学生角色（`jsdm=xs`）** 的 39 个菜单与它们引用的全部 JS 接口（625 条）+ 42 条实测请求；教师/管理端（`jsdm=js`/管理员）的视角、以及“选课/报名/提交”等写接口未实际调用（避免污染账号数据）。
- 部分接口只在特定学年/学期/选课轮次开放，本次（2026-2027 学年第 2 学期未开学、第 1 学期期末）多数写入口为空数据，不代表接口不存在。
- 静态扫描按页面专属 JS 与 DOM 归纳；通用库（jQuery、echarts、jqGrid 等）内路径已剔除；`common_cxKcJbxx`、`query_cxFckContent`、`paycenter_*` 等公共接口在多页复用。
- 原始抓包证据（含个人课表 / 成绩 / 学籍数据）已在整理本文档后删除，不随文档发布；文中不保留任何个人数据。

### 7.3 复核方法（下次自己复查）

1. 用 Chrome 或 Edge 打开 `https://wfw.gdou.edu.cn`，登录一次 CAS。
2. 打开任意菜单页务必带 `&layout=default`；F12 → Network → XHR，勾选 Preserve log；查询一次即可看到 `?doType=query&gnmkdm=<码>` 的请求与响应。
3. 找某页面还调了哪些接口：在 Console 看 `_path`，或直接看该页专属 JS（`/js/.../xxx.js`、`/zftal-ui-v5-1.0.2/...`）里的 `_path + '/xxx/yyy.html'`、`url:`、`$.post/_getJSON/showDialog`。
4. 通用参数模板：`_search=false&nd=<Date.now()>&queryModel.showCount=15&queryModel.currentPage=1&queryModel.sortName=+&queryModel.sortOrder=asc&time=0`。
