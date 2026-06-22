import { useEffect, useState } from 'react'
import { useParams, Link } from 'react-router-dom'
import {
  Breadcrumb,
  Button,
  Card,
  Descriptions,
  Input,
  Space,
  Table,
  Tabs,
  Typography,
  message,
} from 'antd'
import { ReloadOutlined, ArrowLeftOutlined } from '@ant-design/icons'
import { invokeCapability } from '../api'

interface ThreadInfo {
  id: number
  name: string
  state: string
  blockedCount: number
  waitedCount: number
  stackTrace: string[]
}

interface JvmInfo {
  jvmName: string
  jvmVersion: string
  pid: number
  uptimeMs: number
  heap: Record<string, number>
  nonHeap: Record<string, number>
  loadedClassCount: number
  osName: string
  availableProcessors: number
}

export default function InstanceDetailPage() {
  const { instanceId } = useParams<{ instanceId: string }>()
  const [threads, setThreads] = useState<ThreadInfo[]>([])
  const [jvmInfo, setJvmInfo] = useState<JvmInfo | null>(null)
  const [classPattern, setClassPattern] = useState('java.lang.*')
  const [classes, setClasses] = useState<Array<{ name: string; classLoader: string }>>([])
  const [loading, setLoading] = useState(false)

  const loadThreads = async (includeStack = false) => {
    if (!instanceId) return
    const res = await invokeCapability<{ threads: ThreadInfo[] }>(instanceId, 'thread.list', {
      includeStackTrace: includeStack,
      maxStackDepth: 16,
    })
    if (res.status === 'ok' && res.data) {
      setThreads(res.data.threads)
    } else {
      throw new Error(res.errorMessage ?? 'thread.list failed')
    }
  }

  const loadJvm = async () => {
    if (!instanceId) return
    const res = await invokeCapability<JvmInfo>(instanceId, 'jvm.info')
    if (res.status === 'ok' && res.data) {
      setJvmInfo(res.data)
    } else {
      throw new Error(res.errorMessage ?? 'jvm.info failed')
    }
  }

  const loadClasses = async () => {
    if (!instanceId) return
    const res = await invokeCapability<{ classes: Array<{ name: string; classLoader: string }> }>(
      instanceId,
      'class.search',
      { pattern: classPattern, limit: 50 },
    )
    if (res.status === 'ok' && res.data) {
      setClasses(res.data.classes)
    } else {
      throw new Error(res.errorMessage ?? 'class.search failed')
    }
  }

  const refreshAll = async () => {
    setLoading(true)
    try {
      await Promise.all([loadThreads(), loadJvm()])
    } catch (e) {
      message.error(e instanceof Error ? e.message : '加载失败')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    refreshAll()
  }, [instanceId])

  const formatBytes = (bytes: number) => {
    if (bytes < 0) return 'N/A'
    const mb = bytes / 1024 / 1024
    return `${mb.toFixed(1)} MB`
  }

  return (
    <Space direction="vertical" size="large" style={{ width: '100%' }}>
      <Breadcrumb
        items={[
          { title: <Link to="/instances">实例列表</Link> },
          { title: instanceId?.slice(0, 12) + '...' },
        ]}
      />

      <Space>
        <Link to="/instances">
          <Button icon={<ArrowLeftOutlined />}>返回</Button>
        </Link>
        <Button icon={<ReloadOutlined />} onClick={refreshAll} loading={loading}>
          刷新
        </Button>
      </Space>

      <Tabs
        items={[
          {
            key: 'jvm',
            label: 'JVM 信息',
            children: (
              <Card loading={loading}>
                {jvmInfo && (
                  <Descriptions bordered column={2} size="small">
                    <Descriptions.Item label="JVM">{jvmInfo.jvmName}</Descriptions.Item>
                    <Descriptions.Item label="版本">{jvmInfo.jvmVersion}</Descriptions.Item>
                    <Descriptions.Item label="PID">{jvmInfo.pid}</Descriptions.Item>
                    <Descriptions.Item label="运行时长">
                      {(jvmInfo.uptimeMs / 1000).toFixed(0)}s
                    </Descriptions.Item>
                    <Descriptions.Item label="堆内存">
                      {formatBytes(jvmInfo.heap.used)} / {formatBytes(jvmInfo.heap.max)}
                    </Descriptions.Item>
                    <Descriptions.Item label="非堆内存">
                      {formatBytes(jvmInfo.nonHeap.used)}
                    </Descriptions.Item>
                    <Descriptions.Item label="已加载类">
                      {jvmInfo.loadedClassCount}
                    </Descriptions.Item>
                    <Descriptions.Item label="CPU 核数">
                      {jvmInfo.availableProcessors}
                    </Descriptions.Item>
                    <Descriptions.Item label="操作系统" span={2}>
                      {jvmInfo.osName}
                    </Descriptions.Item>
                  </Descriptions>
                )}
              </Card>
            ),
          },
          {
            key: 'threads',
            label: `线程 (${threads.length})`,
            children: (
              <Table
                rowKey="id"
                loading={loading}
                dataSource={threads}
                pagination={{ pageSize: 20 }}
                expandable={{
                  onExpand: async (expanded, row) => {
                    if (expanded && !row.stackTrace) {
                      const res = await invokeCapability<{ threads: ThreadInfo[] }>(
                        instanceId!,
                        'thread.list',
                        { includeStackTrace: true, maxStackDepth: 16 },
                      )
                      const found = res.data?.threads.find((t) => t.id === row.id)
                      if (found?.stackTrace) {
                        setThreads((prev) =>
                          prev.map((t) => (t.id === row.id ? { ...t, stackTrace: found.stackTrace } : t)),
                        )
                      }
                    }
                  },
                  expandedRowRender: (row) => (
                    <pre style={{ margin: 0, fontSize: 12 }}>
                      {(row.stackTrace ?? []).join('\n')}
                    </pre>
                  ),
                }}
                columns={[
                  { title: 'ID', dataIndex: 'id', width: 80 },
                  { title: '名称', dataIndex: 'name' },
                  { title: '状态', dataIndex: 'state', width: 120 },
                  { title: '阻塞次数', dataIndex: 'blockedCount', width: 100 },
                  { title: '等待次数', dataIndex: 'waitedCount', width: 100 },
                ]}
              />
            ),
          },
          {
            key: 'classes',
            label: '类搜索',
            children: (
              <Card>
                <Space style={{ marginBottom: 16 }}>
                  <Input
                    value={classPattern}
                    onChange={(e) => setClassPattern(e.target.value)}
                    placeholder="如 java.lang.*"
                    style={{ width: 300 }}
                  />
                  <Button onClick={loadClasses}>搜索</Button>
                </Space>
                <Table
                  rowKey="name"
                  dataSource={classes}
                  pagination={{ pageSize: 20 }}
                  columns={[
                    { title: '类名', dataIndex: 'name' },
                    { title: 'ClassLoader', dataIndex: 'classLoader', ellipsis: true },
                  ]}
                />
              </Card>
            ),
          },
        ]}
      />

      <Typography.Text type="secondary">
        实例 ID: {instanceId}
      </Typography.Text>
    </Space>
  )
}
