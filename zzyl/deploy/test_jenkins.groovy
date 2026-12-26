// 只执行流水线中的分支判断。检出、凭据、通知、审批和命令均由内存中的替身接管。
def pipelineScript = new GroovyShell().parse(new File('../Jenkinsfile'))
def sha = 'a' * 40
def oldVersion = 'b' * 40 + '-5'

def exercise = { String action, String problem = '', boolean notification = false ->
    def env = [BUILD_NUMBER: '17', ZZYL_APPROVERS: problem == 'approvers' ? '' : 'ops']
    if (notification) env.ZZYL_FAILURE_EMAIL = 'test@example.invalid'
    def params = [ACTION: action, TARGET_SHA: problem == 'old' ? 'b' * 40 : '',
                  ROLLBACK_VERSION: action == 'ROLLBACK' ? oldVersion : '']
    def remote = [url: problem == 'fork' ? 'https://example.invalid/repo' : 'https://github.com/xiaoyu-TAT/qixun-care.git']
    def scm = [userRemoteConfigs: [remote], branches: [[name: problem == 'branch' ? '*/dev' : '*/main']]]
    def events = []
    def enabled = true
    def bindings = [env: env, params: params, scm: scm, currentBuild: [fullDisplayName: 'test']]
    ['pipeline', 'stages', 'script', 'when', 'post', 'always', 'cleanup'].each { key ->
        bindings[key] = { Closure body -> body() }
    }
    ['agent', 'options', 'parameters', 'failure', 'junit', 'archiveArtifacts', 'echo'].each { key ->
        bindings[key] = { ignored -> }
    }
    bindings.unsuccessful = { Closure body -> if (notification) body() }
    bindings.mail = { Map args -> events << 'mail' }
    bindings.stage = { String name, Closure body -> enabled = true; body() }
    bindings.expression = { Closure condition -> enabled = condition() }
    bindings.steps = { Closure body -> if (enabled) body() }
    bindings.dir = { String name, Closure body -> body() }
    bindings.timeout = { Map args, Closure body -> body() }
    bindings.withCredentials = { credentials, Closure body -> body() }
    bindings.file = { Map args -> events << 'credential'; args }
    bindings.string = { Map args -> args }
    bindings.scmGit = { Map args -> args }
    bindings.checkout = { Map args ->
        def branch = args.branches[0].name
        events << branch
        [GIT_COMMIT: problem == 'drift' && branch == sha ? 'd' * 40 : sha]
    }
    bindings.fileExists = { name -> problem == 'occupied' }
    bindings.readFile = { name -> name.endsWith('/origin.json') ? 'deployed-apps' : 'candidate' }
    bindings.deleteDir = { -> events << 'cleanup' }
    bindings.error = { message -> throw new IllegalStateException(message) }
    bindings.input = { Map opts ->
        assert opts.submitter == 'ops'
        assert opts.message.contains('deployed-apps') && opts.message.contains('candidate')
        events << 'approval'
        problem == 'denied' ? null : 'operator'
    }
    bindings.sh = { spec ->
        def cmd = spec instanceof Map ? spec.script : spec
        if (cmd.contains('is-inside-work-tree')) return problem == 'source' ? 0 : 128
        if (cmd.contains('ci_gate.py')) {
            events << 'gate'
            if (problem == 'ci' || (problem == 'retry' && events.count('gate') > 1)) throw new IllegalStateException('CI 未通过')
            return '123.4'
        }
        events << cmd.tokenize().last()
        if (cmd.endsWith('preflight')) return problem == 'schema' ? '' : 'a' * 64
        if (cmd.endsWith('activate')) {
            assert env.ZZYL_APPROVED_BY == 'operator'
            assert env.ZZYL_PLAN == 'a' * 64
        }
        return ''
    }
    pipelineScript.binding = new Binding(bindings)
    try {
        pipelineScript.run()
        assert !problem
    } catch (IllegalStateException blocked) {
        assert problem
        assert !events.contains('activate')
        if (problem in ['occupied', 'source']) assert !events.contains('cleanup')
        if (problem == 'retry') assert !events.contains('images')
        if (problem == 'schema') assert !events.contains('approval')
        if (problem in ['fork', 'branch', 'old', 'drift', 'ci']) assert !events.contains('build')
    }
    events
}

def build = exercise('BUILD')
assert build.indexOf('gate') >= 0 && build.indexOf('gate') < build.indexOf(sha)
assert build.indexOf(sha) < build.indexOf('build') && build.indexOf('build') < build.indexOf('images')
assert build.contains('prepare') && !build.intersect(['credential', 'approval', 'activate'])
assert exercise('BUILD', '', true).contains('mail')
def deploy = exercise('DEPLOY')
def rollback = exercise('ROLLBACK')
for (events in [deploy, rollback]) {
    assert events.findAll { it in ['prepare', 'preflight', 'approval', 'activate', 'cleanup'] } ==
        ['prepare', 'preflight', 'approval', 'activate', 'cleanup']
}
assert !rollback.intersect(['build', 'images', sha])
['fork', 'branch', 'old', 'drift', 'ci', 'source', 'occupied', 'approvers', 'denied', 'retry', 'schema'].each { problem ->
    exercise('DEPLOY', problem)
}
exercise('ROLLBACK', 'denied')
println '已离线核对构建、审批、回退、失败通知及十二种阻断场景。'
