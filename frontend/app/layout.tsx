import type { Metadata } from "next";
import { Roboto } from "next/font/google";
import Link from "next/link";
import "./globals.css";

const roboto = Roboto({ subsets: ["latin"] });

export const metadata: Metadata = {
  title: "Micro CMS",
  description: "A simple blog",
};

export default function RootLayout({
  children,
}: Readonly<{ children: React.ReactNode }>) {
  return (
    <html lang="en" className={roboto.className}>
      <body>
        <header className="site-header">
          <Link href="/" className="brand">
            Micro CMS
          </Link>
        </header>
        {children}
      </body>
    </html>
  );
}
