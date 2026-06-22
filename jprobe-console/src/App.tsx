import { Layout, Menu, Typography } from 'antd'
import { ClusterOutlined } from '@ant-design/icons'
import { Link, Route, Routes, useLocation } from 'react-router-dom'
import InstanceListPage from './pages/InstanceListPage'
import InstanceDetailPage from './pages/InstanceDetailPage'

const { Header, Content } = Layout

export default function App() {
  const location = useLocation()

  return (
    <Layout style={{ minHeight: '100vh' }}>
      <Header style={{ display: 'flex', alignItems: 'center', gap: 24 }}>
        <Typography.Title level={4} style={{ color: '#fff', margin: 0 }}>
          JProbe Console
        </Typography.Title>
        <Menu
          theme="dark"
          mode="horizontal"
          selectedKeys={[location.pathname.startsWith('/instances') ? '/instances' : location.pathname]}
          items={[
            {
              key: '/instances',
              icon: <ClusterOutlined />,
              label: <Link to="/instances">实例管理</Link>,
            },
          ]}
          style={{ flex: 1, minWidth: 0 }}
        />
      </Header>
      <Content style={{ padding: 24 }}>
        <Routes>
          <Route path="/" element={<InstanceListPage />} />
          <Route path="/instances" element={<InstanceListPage />} />
          <Route path="/instances/:instanceId" element={<InstanceDetailPage />} />
        </Routes>
      </Content>
    </Layout>
  )
}
