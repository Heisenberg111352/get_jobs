#!/usr/bin/env node
/**
 * 下载并装配 patchright driver（Maven 版，等价于原 Gradle 的 installPatchrightDriver）。
 *
 * playwright-java 只是壳，真正干活的是它拉起的 Node driver 进程。patchright 是打过
 * 反检测补丁的 Playwright（官方只出 Python/Node/.NET），但 Java 客户端支持
 * -Dplaywright.cli.dir 指向预装 driver 目录，因此可以驱动 patchright 的 Node driver。
 *
 * 目录结构要求： <driverDir>/package/cli.js
 * node 可执行文件用本机的，由 PlaywrightManager 通过 PLAYWRIGHT_NODEJS_PATH 传入。
 *
 * 用法：node scripts/install-patchright-driver.mjs [目标目录]
 * 默认目标：<项目根>/target/patchright-driver
 */
import {spawnSync} from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const projectRoot = path.resolve(__dirname, '..');
const version = '1.62.1';
const driverDir = process.argv[2]
  ? path.resolve(process.argv[2])
  : path.join(projectRoot, 'target', 'patchright-driver');
const packageDir = path.join(driverDir, 'package');
const marker = path.join(driverDir, '.version');

if (fs.existsSync(marker) && fs.readFileSync(marker, 'utf8').trim() === version
  && fs.existsSync(path.join(packageDir, 'cli.js'))) {
  console.log(`patchright-core ${version} 已就绪: ${packageDir}`);
  process.exit(0);
}

fs.rmSync(driverDir, {recursive: true, force: true});
fs.mkdirSync(driverDir, {recursive: true});

const npm = process.platform === 'win32' ? 'npm.cmd' : 'npm';
console.log(`正在下载 patchright-core@${version} ...`);
const result = spawnSync(npm, ['install', `patchright-core@${version}`, '--prefix', driverDir,
  '--no-audit', '--no-fund', '--loglevel=error'], {stdio: 'inherit', shell: process.platform === 'win32'});
if (result.status !== 0) {
  console.error(`npm 安装 patchright-core 失败，退出码 ${result.status}`);
  process.exit(result.status ?? 1);
}

const installed = path.join(driverDir, 'node_modules', 'patchright-core');
if (!fs.existsSync(path.join(installed, 'cli.js'))) {
  console.error(`patchright-core 安装后没找到 cli.js: ${installed}`);
  process.exit(1);
}
fs.cpSync(installed, packageDir, {recursive: true});
fs.writeFileSync(marker, version);
console.log(`patchright driver 已装配: ${packageDir}`);
