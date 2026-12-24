pipeline {
    agent { label 'zzyl-deploy' }
    options {
        skipDefaultCheckout()
        disableConcurrentBuilds()
        timeout(time: 45, unit: 'MINUTES')
    }
    parameters {
        choice(name: 'SOURCE_BRANCH', choices: ['dev', 'main'], description: '选择受信任的构建分支')
        booleanParam(name: 'DEPLOY', defaultValue: false, description: '部署到此节点的本机演示环境')
    }
    stages {
        stage('检出源码') {
            steps {
                deleteDir()
                script {
                    if (!(params.SOURCE_BRANCH in ['dev', 'main'])) {
                        error('只允许构建 dev 或 main 分支')
                    }
                    def revision = checkout scmGit(
                        branches: [[name: "*/${params.SOURCE_BRANCH}"]],
                        userRemoteConfigs: scm.userRemoteConfigs
                    )
                    env.ZZYL_RELEASE = "${revision.GIT_COMMIT.take(12)}-${env.BUILD_NUMBER}"
                    echo "镜像版本 ${env.ZZYL_RELEASE}"
                }
            }
        }
        stage('清理、编译、测试和打包') {
            steps {
                dir('zzyl') { sh './deploy/deploy.sh build' }
            }
            post {
                always {
                    junit testResults: 'zzyl/**/target/surefire-reports/TEST-*.xml', allowEmptyResults: true
                }
            }
        }
        stage('检查 Java 编码规约') {
            steps {
                dir('zzyl') { sh './bin/check-java.sh' }
            }
            post {
                always {
                    archiveArtifacts artifacts: 'zzyl/target/p3c.xml', allowEmptyArchive: true
                }
            }
        }
        stage('构建镜像') {
            steps {
                dir('zzyl') { sh './deploy/deploy.sh images' }
            }
        }
        stage('部署和验证') {
            when { expression { params.DEPLOY } }
            steps {
                withCredentials([file(credentialsId: 'zzyl-deploy-env', variable: 'ZZYL_ENV_FILE')]) {
                    dir('zzyl') { sh './deploy/deploy.sh up' }
                }
            }
        }
    }
    post {
        failure {
            script {
                if (env.ZZYL_FAILURE_EMAIL?.trim()) {
                    mail to: env.ZZYL_FAILURE_EMAIL,
                         subject: "栖巡照护管理平台构建失败 ${currentBuild.fullDisplayName}",
                         body: "分支 ${params.SOURCE_BRANCH}，请检查构建日志 ${env.BUILD_URL}"
                }
            }
        }
    }
}
