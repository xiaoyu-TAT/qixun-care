// 凭据只在核验和切换阶段绑定，文件凭据保持在源码目录外。
def checkedStep(boolean deployment, Closure body) {
    def bindings = []
    if (env.ZZYL_GITHUB_READ_ID?.trim()) {
        bindings.add(string(credentialsId: env.ZZYL_GITHUB_READ_ID, variable: 'ZZYL_GITHUB_TOKEN'))
    }
    if (deployment) {
        bindings.add(file(credentialsId: 'zzyl-deploy-env', variable: 'ZZYL_ENV_FILE'))
    }
    withCredentials(bindings) {
        dir(env.ZZYL_WORK) { body() }
    }
}

def checkoutRevision(String revision) {
    def remote = scm.userRemoteConfigs[0]
    def result = checkout scmGit(
        branches: [[name: revision]],
        userRemoteConfigs: [[url: remote.url, credentialsId: remote.credentialsId,
                             refspec: '+refs/heads/main:refs/remotes/origin/main']]
    )
    return result.GIT_COMMIT
}

def ownedWorkspace = false

pipeline {
    agent { label 'zzyl-deploy' }
    options {
        skipDefaultCheckout()
        disableConcurrentBuilds()
        disableRestartFromStage()
        skipStagesAfterUnstable()
        timeout(time: 60, unit: 'MINUTES')
    }
    parameters {
        choice(name: 'ACTION', choices: ['BUILD', 'DEPLOY', 'ROLLBACK'], description: '默认只构建，切换或回退都需审批')
        string(name: 'TARGET_SHA', defaultValue: '', trim: true, description: '可指定预期的 main 完整提交号，回退时留空')
        string(name: 'ROLLBACK_VERSION', defaultValue: '', trim: true, description: '仅回退使用，填写原发布完整提交号-构建号')
    }
    stages {
        stage('检查来源和独立工作区') {
            steps {
                script {
                    def urls = ['https://github.com/xiaoyu-TAT/qixun-care.git', 'https://github.com/xiaoyu-TAT/qixun-care',
                                'git@github.com:xiaoyu-TAT/qixun-care.git', 'ssh://git@github.com/xiaoyu-TAT/qixun-care.git']
                    if (scm.userRemoteConfigs.size() != 1 || !(scm.userRemoteConfigs[0].url in urls) ||
                            scm.branches.size() != 1 || !(scm.branches[0].name in ['*/main', 'main', 'refs/heads/main'])) {
                        error('请仅从栖巡仓库受信任的 main 加载流水线。')
                    }
                    if (!(env.BUILD_NUMBER ==~ /[1-9][0-9]*/) || !(params.ACTION in ['BUILD', 'DEPLOY', 'ROLLBACK'])) {
                        error('请核对操作类型和构建编号。')
                    }
                    if (params.ACTION == 'ROLLBACK') {
                        if (params.TARGET_SHA || !(params.ROLLBACK_VERSION ==~ /[0-9a-f]{40}-[1-9][0-9]*/)) {
                            error('请只提供原发布的完整版本号。')
                        }
                    } else if (params.ROLLBACK_VERSION) {
                        error('仅回退操作允许指定历史版本。')
                    }
                    if (params.ACTION != 'BUILD' && !env.ZZYL_APPROVERS?.trim()) {
                        error('请先配置审批人。')
                    }
                    env.ZZYL_ACTION = params.ACTION
                    env.ZZYL_WORK = "qixun-delivery-${env.BUILD_NUMBER}"
                    if (fileExists(env.ZZYL_WORK) ||
                            sh(script: 'git rev-parse --is-inside-work-tree >/dev/null 2>&1', returnStatus: true) == 0) {
                        error('请使用全新的 Jenkins 专用工作区，不要复用本机仓库。')
                    }
                    sh 'mkdir "$ZZYL_WORK"'
                    ownedWorkspace = true
                    dir(env.ZZYL_WORK) {
                        env.ZZYL_CHECKOUT = checkoutRevision('*/main')
                        sh 'test "$(git rev-parse origin/main)" = "$ZZYL_CHECKOUT"'
                    }
                    if (params.ACTION == 'ROLLBACK') {
                        env.ZZYL_RELEASE = params.ROLLBACK_VERSION
                    } else {
                        if (params.TARGET_SHA && params.TARGET_SHA != env.ZZYL_CHECKOUT) {
                            error('目标提交与当前 main 不符，请重新确认发布版本。')
                        }
                        env.ZZYL_SHA = env.ZZYL_CHECKOUT
                        env.ZZYL_RELEASE = "${env.ZZYL_SHA}-${env.BUILD_NUMBER}"
                    }
                }
            }
        }
        stage('核实 CI 并按完整提交号检出') {
            when { expression { params.ACTION != 'ROLLBACK' } }
            steps {
                script {
                    checkedStep(false) {
                        env.ZZYL_CI = sh(script: 'python3 -B zzyl/deploy/ci_gate.py "$ZZYL_SHA"', returnStdout: true).trim()
                    }
                    dir(env.ZZYL_WORK) {
                        if (checkoutRevision(env.ZZYL_SHA) != env.ZZYL_SHA) {
                            error('检出提交与已通过 CI 的版本不一致。')
                        }
                        sh 'test "$(git rev-parse HEAD)" = "$ZZYL_SHA" && git diff --quiet HEAD --'
                    }
                }
            }
        }
        stage('清理、编译、测试和打包') {
            when { expression { params.ACTION != 'ROLLBACK' } }
            steps {
                dir("${env.ZZYL_WORK}/zzyl") { sh './deploy/deploy.sh build' }
            }
            post {
                always {
                    junit testResults: "${env.ZZYL_WORK}/zzyl/**/target/surefire-reports/TEST-*.xml", allowEmptyResults: false
                }
            }
        }
        stage('检查 Java 编码规约') {
            when { expression { params.ACTION != 'ROLLBACK' } }
            steps {
                dir("${env.ZZYL_WORK}/zzyl") { sh './bin/check-java.sh' }
            }
            post {
                always {
                    archiveArtifacts artifacts: "${env.ZZYL_WORK}/zzyl/target/p3c.xml", allowEmptyArchive: true
                }
            }
        }
        stage('复核 CI 并构建版本镜像') {
            when { expression { params.ACTION != 'ROLLBACK' } }
            steps {
                script {
                    checkedStep(false) { sh 'python3 -B zzyl/deploy/ci_gate.py "$ZZYL_SHA" "$ZZYL_CI"' }
                }
                dir("${env.ZZYL_WORK}/zzyl") { sh './deploy/deploy.sh images' }
            }
        }
        stage('记录候选镜像') {
            steps {
                dir(env.ZZYL_WORK) { sh 'python3 -B zzyl/deploy/release.py prepare' }
            }
        }
        stage('核验部署环境并人工审批') {
            when { expression { params.ACTION != 'BUILD' } }
            steps {
                script {
                    checkedStep(true) {
                        env.ZZYL_PLAN = sh(script: 'python3 -B zzyl/deploy/release.py preflight', returnStdout: true).trim()
                    }
                    if (!(env.ZZYL_PLAN ==~ /[0-9a-f]{64}/)) {
                        error('未取得有效的部署核验结果。')
                    }
                    def manifest = readFile("${env.ZZYL_WORK}/zzyl/target/delivery/candidate.json")
                    def origin = readFile("${env.ZZYL_WORK}/zzyl/target/delivery/origin.json")
                    timeout(time: 15, unit: 'MINUTES') {
                        def user = input message: "确认在专用演示环境执行 ${params.ACTION}？请核对现场、备份和恢复预案。\n切换起点\n${origin}\n候选版本\n${manifest}",
                                         submitter: env.ZZYL_APPROVERS, submitterParameter: 'APPROVER', ok: '批准切换'
                        if (user instanceof Map) { user = user['APPROVER'] }
                        if (!user?.toString()?.trim()) { error('未取得审批人，已停止切换。') }
                        env.ZZYL_APPROVED_BY = user.toString()
                    }
                }
            }
        }
        stage('再次核验、切换和健康检查') {
            when { expression { params.ACTION != 'BUILD' } }
            steps {
                script {
                    checkedStep(true) { sh 'python3 -B zzyl/deploy/release.py activate' }
                }
            }
        }
    }
    post {
        always {
            script {
                if (ownedWorkspace) {
                    archiveArtifacts artifacts: "${env.ZZYL_WORK}/zzyl/target/delivery/*.json", allowEmptyArchive: true
                }
            }
        }
        unsuccessful {
            script {
                if (env.ZZYL_FAILURE_EMAIL?.trim()) {
                    try {
                        mail to: env.ZZYL_FAILURE_EMAIL,
                             subject: "栖巡交付未成功 ${currentBuild.fullDisplayName}",
                             body: "操作 ${params.ACTION}，请核对最近成功记录和实际容器状态。构建日志 ${env.BUILD_URL}"
                    } catch (Exception ignored) {
                        echo '失败通知未能发送，请检查邮件配置。'
                    }
                } else {
                    echo '未配置邮件通知，请核对构建结果和最近成功记录。'
                }
            }
        }
        cleanup {
            script {
                if (ownedWorkspace && env.ZZYL_WORK == "qixun-delivery-${env.BUILD_NUMBER}") {
                    dir(env.ZZYL_WORK) { deleteDir() }
                }
            }
        }
    }
}
