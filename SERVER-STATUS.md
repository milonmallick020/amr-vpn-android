# Existing server status

- GCP project: `project-a90c88ab-494a-4df6-bc4`
- VM: `india-browser-server`
- Zone: `asia-south1-a`
- Public endpoint: `34.14.198.118`
- OS: Debian 13
- Machine type: `e2-micro`
- VPC: `default`
- Network tag: `amr-vpn`
- GCP ingress firewall rule: `amr-vpn-allow-wireguard` allows UDP 51820 to tag `amr-vpn`
- IPv4 forwarding: enabled persistently via `/etc/sysctl.d/99-amr-vpn.conf`
- WireGuard server interface: `wg0`, address `10.66.66.1/24`, listen port `51820`
- Server public key: `CdJbQE1C/XHbkiY4y1PfiPdBKiwJZqLeLGCa6Y/NQTo=`
- nftables is enabled with a forward policy of drop, allows established/related and `wg0` → `ens4` for `10.66.66.0/24`, and masquerades that IPv4 subnet.
- WireGuard service `wg-quick@wg0` is enabled.
- Current device peer is expected at `10.66.66.2/32`; the device public key changes when the user changes physical phones.

No server private key, device private key or SSH private key is included in this repository.
