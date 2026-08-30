import type { Metadata } from 'next';
import './globals.css';

export const metadata: Metadata = {
  title: 'Greywick Story Workshop',
  description: 'Author versioned detective stories, evidence, timelines, and rules.',
};

export default function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  return (
    <html lang="en">
      <body>{children}</body>
    </html>
  );
}
