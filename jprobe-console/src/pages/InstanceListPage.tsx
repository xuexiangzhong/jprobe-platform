import { useEffect, useState } from 'react'
import { Button, Card, Space, Table, Tag, Typography, message } from 'antd'
import { ReloadOutlined } from '@ant-design/icons'
import { Link } from 'react-router-dom'
import { InstanceInfo, fetchInstances } from '../api'

function statusTag(status: string) {
  switch (status) {
    case 'attached':
      return <Tag color="green">已接入</Tag>
    case 'discovered':
      return <Tag color="blue">已发现</Tag>
    case 'attach_failed':
      return <Tag color="red">Attach 失败</Tag>
    default:
      return <Tag>{status}</Tag>
  }
}

export default function InstanceListPage() {
  const [instances, setInstances] = useState<InstanceInfo[]>([])
  const [loading, setLoading] = useState(false)

  const load = async () => {
    setLoading(true)
    try {
      const data = await fetchInstances()
      setInstances(data)
    } catch (e) {
      message.error(e instanceof Error ? e.message : '加载失败')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    load()
    const timer = setInterval(load, 10_000)
    return () => clearInterval(timer)
  }, [])

  return (
    <Card
      title="实例列表"
      extra={
        <Button icon={<ReloadOutlined />} onClick={load} loading={loading}>
          刷新
        </Button>
      }
    >
      <Space direction="vertical" style={{ width: '100%' }} size="middle">
        <Typography.Text type="secondary">
          Host Agent 自动发现本机 Java 进程，已接入实例可进行诊断
        </Typography.Text>
        <Table
          rowKey="instanceId"
          loading={loading}
          dataSource={instances}
          pagination={false}
          columns={[
            { title: '主机', dataIndex: 'hostname', render: (v: string) => v || '-' },
            { title: '应用', dataIndex: 'appName', render: (v: string) => v || '-' },
            { title: 'PID', dataIndex: 'pid' },
            { title: '主类/命令', dataIndex: 'mainClass', ellipsis: true },
            { title: 'JVM', dataIndex: 'jvmVersion' },
            {
              title: '状态',
              dataIndex: 'status',
              render: (status: string) => statusTag(status),
            },
            {
              title: '操作',
              render: (_: unknown, row: InstanceInfo) =>
                row.status === 'attached' ? (
                  <Link to={`/instances/${row.instanceId}`}>诊断</Link>
                ) : (
                  <Typography.Text type="secondary">不可诊断</Typography.Text>
                ),
            },
          ]}
        />
      </Space>
    </Card>
  )
}
