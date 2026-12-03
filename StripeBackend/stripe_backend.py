import http.server
import os
import socketserver
import json
import urllib.request
import urllib.parse
import base64

PORT = int(os.environ.get("PORT", "4242"))
STRIPE_SECRET_KEY = os.environ.get("STRIPE_SECRET_KEY", "")

class StripeHandler(http.server.SimpleHTTPRequestHandler):
    def do_POST(self):
        if self.path == '/create-payment-intent':
            content_length = int(self.headers['Content-Length'])
            post_data = self.rfile.read(content_length)
            
            try:
                if not STRIPE_SECRET_KEY:
                    raise ValueError("STRIPE_SECRET_KEY environment variable is not set")
                data = json.loads(post_data.decode('utf-8'))
                amount = data.get('amount', 100) # Amount in cents/paise
                currency = data.get('currency', 'inr')
                
                # Call Stripe API
                stripe_url = "https://api.stripe.com/v1/payment_intents"
                req_data = urllib.parse.urlencode({
                    'amount': amount,
                    'currency': currency,
                    'automatic_payment_methods[enabled]': 'true'
                }).encode('utf-8')
                
                req = urllib.request.Request(stripe_url, data=req_data)
                
                auth_str = STRIPE_SECRET_KEY + ":"
                b64_auth = base64.b64encode(auth_str.encode()).decode('ascii')
                req.add_header("Authorization", "Basic " + b64_auth)
                
                with urllib.request.urlopen(req) as response:
                    res_body = response.read()
                    stripe_res = json.loads(res_body.decode('utf-8'))
                    
                    client_secret = stripe_res.get('client_secret')
                    
                    self.send_response(200)
                    self.send_header('Content-Type', 'application/json')
                    self.end_headers()
                    self.wfile.write(json.dumps({'clientSecret': client_secret}).encode('utf-8'))
                    
            except Exception as e:
                self.send_response(500)
                self.send_header('Content-Type', 'application/json')
                self.end_headers()
                self.wfile.write(json.dumps({'error': str(e)}).encode('utf-8'))
        else:
            self.send_response(404)
            self.end_headers()

with socketserver.TCPServer(("", PORT), StripeHandler) as httpd:
    print("Stripe Backend running on port", PORT)
    httpd.serve_forever()
