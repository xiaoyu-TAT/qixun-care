<template>
  <div class="app-container monitor-sheet">
    <div class="sections">
      <section>
        <h2>CPU</h2>
        <table aria-label="CPU 使用情况">
          <thead><tr><th>属性</th><th>值</th></tr></thead>
          <tbody v-if="server.cpu">
            <tr><th>核心数</th><td>{{ server.cpu.cpuNum }}</td></tr>
            <tr><th>用户使用率</th><td>{{ server.cpu.used }}%</td></tr>
            <tr><th>系统使用率</th><td>{{ server.cpu.sys }}%</td></tr>
            <tr><th>当前空闲率</th><td>{{ server.cpu.free }}%</td></tr>
          </tbody>
        </table>
      </section>
      <section>
        <h2>内存</h2>
        <table aria-label="内存使用情况">
          <thead><tr><th>属性</th><th>内存</th><th>JVM</th></tr></thead>
          <tbody>
            <tr>
              <th>总内存</th>
              <td><span v-if="server.mem">{{ server.mem.total }}G</span></td>
              <td><span v-if="server.jvm">{{ server.jvm.total }}M</span></td>
            </tr>
            <tr>
              <th>已用内存</th>
              <td><span v-if="server.mem">{{ server.mem.used }}G</span></td>
              <td><span v-if="server.jvm">{{ server.jvm.used }}M</span></td>
            </tr>
            <tr>
              <th>剩余内存</th>
              <td><span v-if="server.mem">{{ server.mem.free }}G</span></td>
              <td><span v-if="server.jvm">{{ server.jvm.free }}M</span></td>
            </tr>
            <tr>
              <th>使用率</th>
              <td><span v-if="server.mem" :class="{ warning: server.mem.usage > 80 }">{{ server.mem.usage }}%</span></td>
              <td><span v-if="server.jvm" :class="{ warning: server.jvm.usage > 80 }">{{ server.jvm.usage }}%</span></td>
            </tr>
          </tbody>
        </table>
      </section>
      <section class="wide">
        <h2>服务器信息</h2>
        <dl v-if="server.sys">
          <div><dt>服务器名称</dt><dd>{{ server.sys.computerName }}</dd></div>
          <div><dt>操作系统</dt><dd>{{ server.sys.osName }}</dd></div>
          <div><dt>服务器 IP</dt><dd>{{ server.sys.computerIp }}</dd></div>
          <div><dt>系统架构</dt><dd>{{ server.sys.osArch }}</dd></div>
        </dl>
      </section>
      <section class="wide">
        <h2>Java 虚拟机信息</h2>
        <dl>
          <div><dt>Java 名称</dt><dd v-if="server.jvm">{{ server.jvm.name }}</dd></div>
          <div><dt>Java 版本</dt><dd v-if="server.jvm">{{ server.jvm.version }}</dd></div>
          <div><dt>启动时间</dt><dd v-if="server.jvm">{{ server.jvm.startTime }}</dd></div>
          <div><dt>运行时长</dt><dd v-if="server.jvm">{{ server.jvm.runTime }}</dd></div>
          <div class="wide"><dt>安装路径</dt><dd v-if="server.jvm">{{ server.jvm.home }}</dd></div>
          <div class="wide"><dt>项目路径</dt><dd v-if="server.sys">{{ server.sys.userDir }}</dd></div>
          <div class="wide"><dt>运行参数</dt><dd v-if="server.jvm">{{ server.jvm.inputArgs }}</dd></div>
        </dl>
      </section>
      <section class="wide">
        <h2>磁盘状态</h2>
        <div class="disks">
          <table aria-label="磁盘状态">
            <thead>
              <tr>
                <th>盘符路径</th><th>文件系统</th><th>盘符类型</th>
                <th>总大小</th><th>可用大小</th><th>已用大小</th><th>已用百分比</th>
              </tr>
            </thead>
            <tbody v-if="server.sysFiles">
              <tr v-for="(sysFile, index) in server.sysFiles" :key="index">
                <th>{{ sysFile.dirName }}</th>
                <td>{{ sysFile.sysTypeName }}</td>
                <td>{{ sysFile.typeName }}</td>
                <td>{{ sysFile.total }}</td>
                <td>{{ sysFile.free }}</td>
                <td>{{ sysFile.used }}</td>
                <td :class="{ warning: sysFile.usage > 80 }">{{ sysFile.usage }}%</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </div>
  </div>
</template>

<script setup>
import { getServer } from '@/api/monitor/server'

const server = ref([])
const { proxy } = getCurrentInstance()

function getList() {
  proxy.$modal.loading("正在加载服务监控数据，请稍候！")
  getServer().then(response => {
    server.value = response.data
    proxy.$modal.closeLoading()
  })
}

getList()
</script>

<style scoped lang="scss">
@use '../panels';

table {
  width: 100%;
  border-collapse: collapse;
  text-align: right;
  color: var(--ink);
  font-variant-numeric: tabular-nums;
}
th, td {
  border-bottom: 1px solid var(--rule);
  padding: 13px 6px;
  line-height: 1.6;
  overflow-wrap: anywhere;
}
th { color: var(--secondary); font-weight: 400; }
th:first-child { text-align: left; padding-left: 0; }
thead th { font-size: 13px; border-bottom-color: var(--line); white-space: nowrap; }
.disks { overflow-x: auto; }
.disks table { min-width: 680px; }
.disks th, .disks td { padding-inline: 12px; }
.disks th:first-child { padding-left: 0; min-width: 112px; }
.disks :is(th, td):nth-child(-n+3) { text-align: left; }
.disks :is(th, td):nth-last-child(-n+4) { white-space: nowrap; }
.warning { color: var(--el-color-danger); font-weight: 600; }
</style>
