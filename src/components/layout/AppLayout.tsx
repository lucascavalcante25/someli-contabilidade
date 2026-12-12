import { useState } from 'react';
import { Navigate, Outlet } from 'react-router-dom';
import { useAuth } from '@/contexts/AuthContext';
import Sidebar from './Sidebar';
import MobileSidebar from './MobileSidebar';
import Toolbar from './Toolbar';
import NotificationsLoginModal from '@/components/NotificationsLoginModal';
import { useIsMobile } from '@/hooks/useMediaQuery';
import { motion } from 'framer-motion';
import { ChatProvider } from '@/contexts/ChatContext';
import ChatPainel, { useMargemDoChat } from '@/components/chat/ChatPainel';

export default function AppLayout() {
  const { isAuthenticated } = useAuth();
  if (!isAuthenticated) return <Navigate to="/login" replace />;
  return (
    <ChatProvider>
      <LayoutComChat />
    </ChatProvider>
  );
}

function LayoutComChat() {
  const [collapsed, setCollapsed] = useState(false);
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);
  const isMobile = useIsMobile();
  const margemChat = useMargemDoChat();

  const contentMargin = isMobile ? 0 : collapsed ? 72 : 208;

  return (
    <div className="app-shell min-h-screen bg-background overflow-x-hidden">
      <div className="hidden md:block">
        <Sidebar collapsed={collapsed} onToggle={() => setCollapsed(c => !c)} />
      </div>

      <MobileSidebar open={mobileMenuOpen} onOpenChange={setMobileMenuOpen} />

      <motion.div
        animate={{
          marginLeft: contentMargin,
          marginRight: margemChat,
          width: `calc(100% - ${contentMargin + margemChat}px)`,
        }}
        transition={{ duration: 0.2, ease: [0.25, 0.1, 0.25, 1] }}
        className="flex flex-col min-h-screen min-w-0 overflow-x-hidden"
      >
        <Toolbar onMenuClick={() => setMobileMenuOpen(true)} />
        <main className="flex-1 min-w-0 p-4 sm:p-6 pb-[max(1rem,env(safe-area-inset-bottom))]">
          <Outlet />
        </main>
      </motion.div>
      <ChatPainel />
      <NotificationsLoginModal />
    </div>
  );
}
